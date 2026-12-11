#!/usr/bin/env bash
# Met en ligne l'image d'un commit sur Render, attend que CETTE version réponde, vérifie le service,
# et remet la version précédente si quelque chose échoue.
set -euo pipefail

: "${VERSION:?}" "${IMAGE:?}" "${API_URL:?}" "${RENDER_DEPLOY_HOOK_URL:?secret RENDER_DEPLOY_HOOK_URL manquant}"
API_URL="${API_URL%/}"
WAIT_SECONDS="${WAIT_SECONDS:-900}"
[[ "$VERSION" =~ ^[0-9a-f]{40}$ ]] || { echo "Version invalide : empreinte complète de commit attendue" >&2; exit 1; }

summary() { echo "$1"; [ -z "${GITHUB_STEP_SUMMARY:-}" ] || echo "$1" >> "$GITHUB_STEP_SUMMARY"; }
# 120 s : une instance gratuite en veille met une à deux minutes à répondre
online() { curl -s --max-time 120 "$API_URL/actuator/info" | sed -n 's/.*"version":"\([^"]*\)".*/\1/p' || true; }

trigger() {
  local separator='?'
  [[ "$RENDER_DEPLOY_HOOK_URL" == *\?* ]] && separator='&'
  local image="${IMAGE}:$1"
  image="${image//\//%2F}"
  # L'adresse du hook est un secret : elle n'apparaît dans aucun journal
  curl -fsS -o /dev/null -X POST --max-time 60 "${RENDER_DEPLOY_HOOK_URL}${separator}imgURL=${image/:/%3A}" 2>/dev/null \
    || { echo "Render a refusé la demande de déploiement" >&2; return 1; }
}

wait_for() {
  local deadline=$((SECONDS + WAIT_SECONDS))
  until [ "$(online)" = "$1" ]; do
    [ "$SECONDS" -lt "$deadline" ] || return 1
    sleep 10
  done
}

verify() {
  local health home
  health="$(curl -fsS --max-time 60 "$API_URL/actuator/health/readiness")" || return 1
  home="$(curl -fsS --max-time 60 "$API_URL/api/v1/home")" || return 1
  [[ "$health" == *'"UP"'* && "$home" == *'"collections"'* ]] \
    && [ "$(curl -s -o /dev/null -w '%{http_code}' --max-time 60 "$API_URL/api/v1/admin/settings")" = 401 ]
}

previous="$(online)"
echo "Version en ligne : ${previous:-inconnue}"
trigger "$VERSION"
if wait_for "$VERSION" && verify; then
  summary "✅ Version \`${VERSION:0:7}\` en ligne et vérifiée (précédente : \`${previous:0:7}\`)."
  exit 0
fi

summary "❌ Version \`${VERSION:0:7}\` : le service ne répond pas comme attendu."
if [[ "$previous" =~ ^[0-9a-f]{40}$ ]] && [ "$previous" != "$VERSION" ] && [ "$(online)" != "$previous" ]; then
  trigger "$previous" && wait_for "$previous" && summary "↩️ Retour automatique à la version \`${previous:0:7}\`."
else
  summary "La version précédente est restée en ligne."
fi
exit 1
