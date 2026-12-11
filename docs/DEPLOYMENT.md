# Mise en production et exploitation

| Élément | Où | Défini par |
| --- | --- | --- |
| Site | Vercel — https://not-classic.vercel.app | `vercel.json` du dépôt `frontend` |
| API | Render — https://notclassic-api.onrender.com | `render.yaml` |
| PostgreSQL 16 (données et médias) | Render, réseau privé | `render.yaml` |
| Images Docker | `ghcr.io/not-classic/backend:<commit>` | `.github/workflows/pipeline.yml` |

## Première mise en service

1. Le pipeline de `main` publie la première image. GitHub > organisation > Packages > `backend` > Package settings :
   visibilité **Public** (Render la télécharge sans identifiant).
2. Render > New > **Blueprint** > dépôt `backend`. Renseigner `ADMIN_EMAIL`. Les autres secrets sont générés.
3. Render > `notclassic-api` > Settings > **Deploy Hook** : copier l'adresse dans GitHub, dépôt `backend` >
   Settings > Environments > `production` > secret `RENDER_DEPLOY_HOOK_URL`.
4. GitHub, dépôt `backend` > Settings > Variables : `API_URL` = adresse de l'API. Le déploiement automatique est actif.
5. Mot de passe du back-office : Render > `notclassic-api` > Environment > `ADMIN_PASSWORD`.

Si Render attribue une autre adresse que `notclassic-api.onrender.com`, la reporter dans `vercel.json` (frontend) et `API_URL`.

## Stratégie de déploiement

Render démarre la nouvelle version à côté de l'ancienne et ne bascule le trafic que lorsque `/actuator/health/readiness`
répond : pas de coupure, et une version qui ne démarre pas n'est jamais exposée. `scripts/deploy.sh` attend ensuite que
`/actuator/info` annonce le bon commit, vérifie le service, et redéploie la version précédente en cas d'échec.

Les deux versions partagent la base le temps de la bascule : une migration Flyway doit rester compatible avec la version
précédente (ajouter d'abord, supprimer dans une version ultérieure). Un retour arrière ne défait jamais une migration.

## Surveillance

- Santé : `/actuator/health/readiness` — version en ligne : `/actuator/info` — journaux : Render > Logs.
- Un échec de pipeline ou de déploiement est notifié par e-mail par GitHub et par Render.

## Limites de l'offre gratuite

- API mise en veille après 15 minutes sans visite ; réveil en une à deux minutes.
- **Base supprimée 30 jours après sa création** (puis 14 jours de grâce), sans sauvegarde.
- Ports SMTP 25, 465 et 587 bloqués : fournisseur d'e-mails acceptant le port 2525.
- Vercel gratuit est réservé à un usage non commercial.

## Passer en production réelle (avant la première vraie vente)

1. `render.yaml` : offres payantes pour l'API et la base ; retirer `,classpath:db/demo` de `FLYWAY_LOCATIONS` ;
   `DB_POOL_SIZE` à 10. Créer une **nouvelle** base : les données de démonstration ne se retirent pas d'une base existante.
2. Vercel : offre Pro.
3. E-mails : `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` avec un domaine vérifié.
4. Nom de domaine : l'ajouter dans Vercel, puis mettre à jour `FRONTEND_URL` et `CORS_ALLOWED_ORIGINS`.
5. Sauvegardes : vérifier qu'une restauration fonctionne avant l'ouverture.
