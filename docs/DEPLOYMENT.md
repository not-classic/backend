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

## E-mails avec Gmail

L'API envoie ses e-mails par l'API Gmail (HTTPS) : les ports SMTP sont bloqués sur l'offre gratuite de Render.

1. [Google Cloud](https://console.cloud.google.com/projectcreate), connecté avec le **compte Gmail de la boutique** : créer un projet.
2. Activer l'[API Gmail](https://console.cloud.google.com/apis/library/gmail.googleapis.com).
3. [Google Auth Platform](https://console.cloud.google.com/auth/overview) : nom « NOT CLASSIC », audience **External**. Puis
   Audience > **Publish app** : en mode « Testing », l'autorisation expire au bout de 7 jours.
4. Clients > Create client > **Desktop app** > Download JSON.
5. `node scripts/gmail-authorize.mjs` : se connecter, accepter l'envoi d'e-mails (Google prévient que l'application n'est pas
   vérifiée, ce qui est normal pour un usage interne). Un e-mail de test arrive dans la boîte.
6. Render > `notclassic-api` > Environment > Add from .env : coller `.env.gmail`, enregistrer et déployer, puis supprimer le fichier.

Alertes « nouvelle commande » : envoyées à `ADMIN_EMAIL`, ou à l'adresse réglée dans Back-office > Paramètres >
`admin.notification.email`. Limite d'un compte Gmail classique : environ 500 destinataires par jour. Un changement du mot de
passe Google peut révoquer l'autorisation : relancer alors l'étape 5. Les e-mails en échec sont réessayés automatiquement.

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
- Ports SMTP 25, 465 et 587 bloqués : les e-mails passent par l'API Gmail.
- Vercel gratuit est réservé à un usage non commercial.

## Passer en production réelle (avant la première vraie vente)

1. `render.yaml` : offres payantes pour l'API et la base ; retirer `,classpath:db/demo` de `FLYWAY_LOCATIONS` ;
   `DB_POOL_SIZE` à 10. Créer une **nouvelle** base : les données de démonstration ne se retirent pas d'une base existante.
2. Vercel : offre Pro.
3. E-mails : Gmail convient pour démarrer ; au-delà, un fournisseur spécialisé avec le domaine de la marque améliore la réception.
4. Nom de domaine : l'ajouter dans Vercel, puis mettre à jour `FRONTEND_URL` et `CORS_ALLOWED_ORIGINS`.
5. Sauvegardes : vérifier qu'une restauration fonctionne avant l'ouverture.
