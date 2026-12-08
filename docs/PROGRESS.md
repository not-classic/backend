# NOT CLASSIC — Avancement

Dernière mise à jour : 8 décembre 2026.

## Sprint en cours

**Sprint 0 — Socle : terminé.** Prochain : Sprint 1 — Catalogue + back-office produits.

## Sprint 0 — fait

### Infrastructure
- Dépôt git (`main`), `.gitignore`, `.editorconfig`, `.env.example`.
- `docker-compose.yml` : PostgreSQL 16, MinIO + création du bucket `notclassic-media` (lecture publique), Mailpit.
- CI GitHub Actions (`.github/workflows/ci.yml`) : `./mvnw verify` (avec Testcontainers) + `npm ci && lint && build`.

### Backend (`BACKEND/`)
- Spring Boot 3.5.16, Java 21, Maven Wrapper 3.9.16. Dépendances : Web, Security, Data JPA, Validation, Flyway,
  MapStruct 1.6.3, Lombok, springdoc 2.8.17, jjwt 0.13, Bucket4j 8.23, Mail, Thymeleaf, Actuator, Testcontainers, JaCoCo.
- Profils `dev` / `test` / `prod` ; `ddl-auto: validate` (le schéma appartient à Flyway) ; threads virtuels activés.
- **`V1__init.sql`** : les 38 tables du dossier de conception §7, toutes les contraintes de
  `uml/contraintes-postgresql.sql`, + paramètres `site_setting` par défaut (lien WhatsApp, COD, devises, réservation).
- `shared` : `Money` + `CurrencyCode` (XOF 0 décimale, EUR 2), `MoneyDto`, `LocalizedText` (jsonb fr/en),
  `BaseEntity` (audit), `ApiException` + `GlobalExceptionHandler` (RFC 7807 avec `code` stable et `errors`),
  `AppProperties` validées au démarrage, `Clock` injectable, `TokenGenerator` (jetons opaques + SHA-256), OpenAPI.
- `security` : JWT HS256 (access 15 min), refresh token opaque 30 j **haché en base, à rotation, avec détection de
  réutilisation** (révocation de toute la famille) ; BCrypt(12) ; anti-énumération (hash factice) ; 401/403/429 en
  ProblemDetail ; rate limiting par IP sur `/api/v1/auth/**` et `/api/v1/webhooks/**` ; CORS configurable.
  Endpoints : `POST /api/v1/auth/register | login | refresh | logout`.
- Packages des 12 autres modules créés (vides) avec la structure `api/application/domain/infrastructure`.
- Tests : 13 unitaires (`Money`, `LocalizedText`, `JwtService`, jetons) + 10 d'intégration PostgreSQL réel
  (schéma complet, XOR panier, paiement confirmé unique, cohérence des totaux, stock ≥ 0, parcours d'authentification).

### Frontend (`FRONTEND/`)
- Vite 8 + React 18.3 + TypeScript 5.9 (strict), Tailwind 4, ESLint 10 (typescript-eslint, react-hooks).
- Thème : noir `#111111` dominant, rouge `#E30613` réservé aux CTA, titres capitales condensées ; `prefers-reduced-motion`
  respecté (CSS + `MotionConfig reducedMotion="user"`).
- Layout : header fixe (transparent → noir au scroll), menu mobile plein écran, navigation HOME / SHOP / CUSTOM STUDIO /
  OUR MINDSET / CONTACT, sélecteur FR/EN, footer ; transitions de page lentes et révélations au scroll (Framer Motion).
- Routing avec code-splitting par route ; pages squelettes (Home avec accroche + EXPLORE THE COLLECTION, Shop, Studio,
  Mindset, Contact, 404).
- i18n FR/EN (détection navigateur, mémorisée) ; client Axios (Accept-Language, Bearer, refresh unique partagé,
  normalisation ProblemDetail) ; TanStack Query ; store Zustand d'authentification ; `formatMoney` XOF/EUR.
- Logo : variante blanche générée (`public/brand/logo-white.webp`) pour le fond sombre.

## Reste à faire (prochains sprints)

- Sprint 1 : modules `catalog`, `media`, `content` ; pages HOME/SHOP/fiche produit ; admin ; `V2__seed_demo.sql`.
- Sprint 2 : Custom Studio. Sprint 3 : panier, checkout, paiement. Sprint 4 : communauté, notifications, fournisseur,
  stats. Sprint 5 : finitions, SEO, performance, accessibilité.

## Écarts et précisions par rapport à la conception

Le modèle physique (`uml/13`) ne détaille que 5 tables ; les colonnes des 33 autres ont été déduites des diagrammes
de classes 02–04 et des règles de gestion. Choix notables :

| Sujet | Décision | Raison |
| --- | --- | --- |
| `color.name` | `jsonb` (fr/en) au lieu de `String` | ENF-10 : le nom de couleur est affiché et traduisible ; ajout de `code` unique |
| `product.fabric_details` | `jsonb` ; `composition` reste `text` | Détails du tissu = texte rédigé, donc traduisible |
| `design.tags` | `text[]` + index GIN | Index GIN demandé par `contraintes-postgresql.sql` |
| Contraintes ajoutées | `reserved_quantity <= stock_quantity`, bornes 0..1 des zones, offsets −0,5..0,5, `scale` ∈ ]0,1], totaux de commande (`total = sous-total + livraison − remise`), format `NC-AAAAMMJJ-XXXX`, un placement par zone et par création, un `community_join_event` par commande | Intégrité des RG-03, RG-05, RG-10, UC11 |
| `customer_order` | Colonnes ajoutées : `access_token_hash` (jeton commande invité), `shipping_country`, `reservation_expires_at`, `locale`, `version` | Commande invité, résolution du prestataire par pays, job d'expiration (RG-05) |
| États fournisseur | `BROUILLON, ENVOYE, ACCEPTE, EN_PRODUCTION, RECU, ANNULE` | Seul `BROUILLON` est nommé dans `uml/07` |
| Moyens de paiement | `ORANGE_MONEY, MOOV_MONEY, CARD, CASH_ON_DELIVERY` | Dossier §1 et UC10 |
| Valeurs d'états commande/paiement | En français, comme les diagrammes 08/09 (`EN_ATTENTE_PAIEMENT`, `CONFIRME`…) | Cohérence avec `uq_payment_confirmed WHERE status = 'CONFIRME'` |
| `stock_movement`, `order_item`, `design_placement`, `refresh_token` | `created_at` seulement | Journaux / lignes immuables |
| Endpoint `POST /auth/logout` | Ajouté | Révocation explicite du refresh token |
| Données de démo | Dossier `db/demo` chargé par Flyway **uniquement en profil dev** | Le numéro `V2` est donc réservé à la démo : les migrations de schéma suivantes commencent à `V3` |

## Points d'attention

- **Poste de dev** : le JDK par défaut est Java 20 ; utiliser `JAVA_HOME=~/.jdks/corretto-21.0.7` pour le build.
- Le refresh token est persisté dans `localStorage` côté front (contrat API : refresh par corps JSON). Risque XSS
  accepté en V1, à réévaluer (cookie `HttpOnly`) avant la mise en production.
- Le rate limiting est en mémoire (instance unique) ; à partager (Redis/PostgreSQL) si l'API est répliquée.
- Le lien WhatsApp est un placeholder (`https://chat.whatsapp.com/REPLACE_ME`) à saisir par l'admin.
- Polices de titre (Anton ou équivalent) à auto-héberger au Sprint 1 ; repli système condensé en attendant.
- Bundle JS initial ≈ 149 Ko gzip (React, Router, Framer Motion, i18n, Query) : à surveiller pour le LCP (Sprint 5).
