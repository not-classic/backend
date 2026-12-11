// Autorise NOT CLASSIC à ENVOYER des e-mails depuis un compte Gmail (jamais à lire la boîte), puis envoie un e-mail de test.
//   node scripts/gmail-authorize.mjs                      (prend le dernier client_secret_*.json du dossier Téléchargements)
//   node scripts/gmail-authorize.mjs chemin/client.json
// Résultat : fichier .env.gmail, ignoré par Git, à coller dans Render puis à SUPPRIMER. Aucune clé n'est affichée.
import { createHash, randomBytes } from 'node:crypto'
import { spawn } from 'node:child_process'
import { createServer } from 'node:http'
import { readdirSync, readFileSync, statSync, writeFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const OUTPUT = fileURLToPath(new URL('../.env.gmail', import.meta.url))
const stop = (message) => {
  console.error(`\n✗ ${message}`)
  process.exit(1)
}

function latestDownload() {
  const dir = join(homedir(), 'Downloads')
  const files = readdirSync(dir).filter((f) => /^client_secret.*\.json$/.test(f)).map((f) => join(dir, f))
  return files.sort((a, b) => statSync(b).mtimeMs - statSync(a).mtimeMs)[0]
}

const source = process.argv[2] ?? latestDownload()
if (!source) stop('Aucun fichier client_secret_*.json dans Téléchargements : le télécharger depuis Google Cloud > Clients.')
const client = JSON.parse(readFileSync(source, 'utf8')).installed
if (!client) stop("Le client OAuth doit être de type « Application de bureau » (Desktop app).")

const state = randomBytes(24).toString('base64url')
const verifier = randomBytes(48).toString('base64url')

const server = createServer()
await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve))
const redirectUri = `http://127.0.0.1:${server.address().port}`
const url = `https://accounts.google.com/o/oauth2/v2/auth?${new URLSearchParams({
  client_id: client.client_id,
  redirect_uri: redirectUri,
  response_type: 'code',
  scope: 'openid email https://www.googleapis.com/auth/gmail.send',
  access_type: 'offline',
  prompt: 'consent',
  state,
  code_challenge: createHash('sha256').update(verifier).digest('base64url'),
  code_challenge_method: 'S256',
})}`

console.log(`Connecte-toi avec le compte Gmail de la boutique. Si le navigateur ne s'ouvre pas :\n\n${url}\n`)
const opener = process.platform === 'win32' ? ['rundll32', ['url.dll,FileProtocolHandler', url]] : [process.platform === 'darwin' ? 'open' : 'xdg-open', [url]]
spawn(opener[0], opener[1], { stdio: 'ignore', detached: true }).on('error', () => undefined).unref()

const timer = setTimeout(() => stop('Délai de 10 minutes dépassé : relancer le script.'), 600_000)
const code = await new Promise((resolve) => {
  server.on('request', (request, response) => {
    const params = new URL(request.url, redirectUri).searchParams
    const valid = params.get('state') === state && params.get('code')
    response.writeHead(valid ? 200 : 400, { 'Content-Type': 'text/html; charset=utf-8' })
    response.end(`<meta charset="utf-8"><p style="font:18px sans-serif;margin:4rem">${valid ? 'C’est bon, tu peux fermer cet onglet.' : 'Autorisation refusée ou incomplète.'}</p>`)
    if (valid) resolve(params.get('code'))
    else if (params.get('error')) stop(`Google a répondu : ${params.get('error')}`)
  })
})
clearTimeout(timer)
server.close()
server.closeAllConnections()

const tokenResponse = await fetch('https://oauth2.googleapis.com/token', {
  method: 'POST',
  body: new URLSearchParams({ grant_type: 'authorization_code', code, client_id: client.client_id, client_secret: client.client_secret, redirect_uri: redirectUri, code_verifier: verifier }),
})
const tokens = await tokenResponse.json()
if (!tokenResponse.ok || !tokens.refresh_token) stop(`Google n'a pas fourni d'autorisation durable (${tokens.error ?? tokenResponse.status}).`)
if (!tokens.scope?.includes('gmail.send')) stop("La case « Envoyer des e-mails en votre nom » n'a pas été cochée : relancer et la cocher.")
const address = JSON.parse(Buffer.from(tokens.id_token.split('.')[1], 'base64url').toString()).email

const subject = Buffer.from('NOT CLASSIC : les e-mails fonctionnent ✓').toString('base64')
const body = Buffer.from("La boutique peut maintenant envoyer ses e-mails depuis cette adresse.\n\nThink different. Wear different.").toString('base64')
const sent = await fetch('https://gmail.googleapis.com/upload/gmail/v1/users/me/messages/send?uploadType=media', {
  method: 'POST',
  headers: { Authorization: `Bearer ${tokens.access_token}`, 'Content-Type': 'message/rfc822' },
  body: [`From: NOT CLASSIC <${address}>`, `To: ${address}`, `Subject: =?UTF-8?B?${subject}?=`, 'MIME-Version: 1.0', 'Content-Type: text/plain; charset=UTF-8', 'Content-Transfer-Encoding: base64', '', body].join('\r\n'),
})
if (!sent.ok) stop(`Gmail a refusé l'e-mail de test (HTTP ${sent.status}). L'API Gmail est-elle activée dans le projet Google Cloud ?`)

writeFileSync(OUTPUT, [`GMAIL_CLIENT_ID=${client.client_id}`, `GMAIL_CLIENT_SECRET=${client.client_secret}`, `GMAIL_REFRESH_TOKEN=${tokens.refresh_token}`, `MAIL_FROM=NOT CLASSIC <${address}>`, ''].join('\n'), { mode: 0o600 })
console.log(`✓ E-mail de test envoyé : regarde la boîte de réception.
✓ Réglages enregistrés dans BACKEND/.env.gmail

À faire : Render > notclassic-api > Environment > Add from .env > coller le contenu du fichier > Save, rebuild and deploy.
Puis supprimer .env.gmail et le fichier client_secret téléchargé.`)
process.exit(0)
