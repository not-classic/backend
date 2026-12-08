# NOT CLASSIC — Avancement

Dernière mise à jour : 9 décembre 2026.

## Sprint en cours

**Sprint 1 — Catalogue + back-office produits : terminé.** Médias stockés dans PostgreSQL (décision du 9 décembre 2026).
Prochain : Sprint 2 — Custom Studio.

## Sprint 1 — fait

### Backend
- **`catalog`** : entités `Category`, `Collection` (+ `CollectionProduct` ordonnée), `Product`, `ProductVariant`
  (stock libre, niveaux IN_STOCK/LOW_STOCK/SOLD_OUT, `reserve/release/commitReservation` prêts pour le Sprint 3),
  `ProductMedia`, `Color`, `Size`, `GarmentType`, `SizeGuide`, `StockMovement` (journal).
  - API publique : `GET /catalog/categories | collections | collections/{slug} | facets | products | products/{slug}`,
    filtres catégorie, collection, type de collection (éditions limitées / spéciales), couleurs, tailles, prix,
    disponibilité, recherche `q`, tri en liste blanche (`createdAt`, `price`). Textes résolus via `Accept-Language`.
  - Admin (`ADMIN`) : CRUD produits, variantes (SKU généré, stock initial et ajustements journalisés, refus sous la
    quantité réservée), médias, statut (publication impossible sans variante active), catégories, collections
    (ordre des produits), données de référence des formulaires.
- **`media`** : `POST /admin/media` (multipart, 10 Mo) ; type détecté sur les **octets** (JPEG, PNG, WebP, AVIF, MP4),
  dimensions des images ; **stockage dans PostgreSQL** (`V4__media_file.sql`, table `media_file`, `bytea` en stockage
  TOAST EXTERNAL, empreinte SHA-256) derrière le port `MediaStorage`. Diffusion publique `GET /api/v1/media/{clé}` :
  cache d'un an `immutable`, ETag = SHA-256 (304 sans relire les octets), requêtes `Range` (206) pour les vidéos.
- **`content`** : `GET /home` (hero, collections, exclusivités, nouveautés, philosophie), `GET /content/mindset`,
  `GET /content/settings` (paramètres publics), `GET/PUT /admin/settings/{key}` avec validation par famille de clés
  (lien WhatsApp `https://chat.whatsapp.com/…`, booléens, taux, URL, e-mail, JSON fr/en).
- Cache HTTP (ENF-03) : `Cache-Control: public, max-age=60` + `Vary: Accept-Language` + ETag (304) sur les lectures publiques.
- Migrations : `V3__content_settings.sql` (réglages HOME, contact, réseaux) ; `db/demo/V2__seed_demo.sql` (dev) :
  4 catégories, 6 couleurs, 6 tailles, 4 types + guides des tailles, 3 collections, 8 produits (dont 1 brouillon),
  30 variantes avec ruptures et stocks faibles, médias, blocs Mindset, **compte admin de dev**
  `admin@notclassic.local` / `NotClassic-Admin-2026`.
- Tests : **56 unitaires** (domaine produit/variante/collection, règles des paramètres, détection des médias, slugs, tri)
  et **26 d'intégration** (parcours admin complet, droits ADMIN/OPERATOR/CUSTOMER, démo appliquée sur une base dédiée
  et API publique vérifiée, ETag/304, upload).

### Frontend
- HOME : hero plein écran (image/vidéo paramétrable, parallaxe douce), dernières collections, pièces exclusives,
  philosophie — branchée sur `GET /home`.
- SHOP : onglets catégories + éditions limitées / collections spéciales, en-tête de collection, panneau de filtres
  (couleur, taille, prix, disponibilité, tri), filtres dans l'URL, chargement progressif, états vide / erreur.
- Fiche produit `/shop/:slug` : galerie (défilement mobile, grille desktop), lightbox avec zoom ×2,5 qui suit le
  pointeur, choix couleur / taille (tailles épuisées barrées), message de stock, **ADD TO CART désactivé si épuisé**,
  guide des tailles en modale, description / composition / livraison.
- Panier local (Zustand persistant) + compteur dans le header, en attendant l'API panier du Sprint 3.
- Back-office `/admin` (bundle séparé) : connexion, produits (liste, recherche, filtre statut), édition complète
  (infos fr/en, prix, collections, publication, variantes et stock, médias par upload ou URL), collections
  (ordre des produits, couverture), catégories, paramètres du site.
- Polices auto-hébergées (Anton, Inter variable), visuels de démo en WebP, modale accessible (focus, Échap, piège de tabulation).

### Écarts et précisions du Sprint 1

| Sujet | Décision | Raison |
| --- | --- | --- |
| `GET /catalog/products` | Filtre de taille = `size` (contrat de la route) ; taille de page = **`pageSize`** | Conflit dans le contrat : `size` désignait à la fois la pagination et le filtre |
| Endpoints ajoutés | `GET /catalog/facets`, `GET /content/settings`, `GET /admin/catalog/reference-data`, `PATCH /admin/products/{id}/status`, `PUT/DELETE` variantes et médias | Filtres de la boutique, paramètres publics, formulaires admin |
| Tri public | Liste blanche `createdAt` (= date de publication) et `price` ; tout autre tri retombe sur « nouveautés » | Pas de tri sur une colonne arbitraire |
| Couleur / taille d'une variante | Immuables (422) : créer une nouvelle variante | Préserve l'historique de stock et les futures lignes de commande |
| Suppression | Produit / catégorie / collection : suppression définitive, 409 si référencés ; archiver un produit déjà vendu | Contraintes `RESTRICT` du schéma |
| HOME | Hero, textes de philosophie, contact et réseaux dans `site_setting` (V3) ; visuel par défaut `/brand/hero.webp` servi par le front | ENF-08 sans table supplémentaire |
| Back-office | Interface en français uniquement | Outil interne de l'équipe ; la boutique reste FR/EN |
| Couche application | Les services de lecture renvoient directement les DTO (mapping MapStruct dans la transaction) | `open-in-view: false` : pas de chargement paresseux hors transaction |
| Port PostgreSQL de dev | **5433** côté hôte (docker-compose, `application-dev.yml`, `.env.example`) | Un PostgreSQL Windows occupe souvent 5432 (c'est le cas sur le poste de dev) |
| Erreur de stockage | `503 media.storage-unavailable` ; l'admin peut ajouter un média par URL | Message explicite plutôt qu'une 500 |
| **Stockage des médias** | **PostgreSQL** (table `media_file`, 39ᵉ table) au lieu de S3/MinIO ; AWS SDK et MinIO retirés ; diagrammes 05, 11, 12 et CLAUDE.md mis à jour | Décision client du 9 décembre 2026 (les images MinIO ne sont de toute façon plus publiées) |
| URL des médias | Relatives (`/api/v1/media/…`), servies par l'API derrière le même domaine que le front | Pas de domaine de stockage séparé ; un CDN pourra mettre en cache ce chemin (contenu immuable) |

## Points ouverts (à trancher)

1. **Médias en base — à surveiller.** La base grossit avec les médias (10 Mo max par fichier) : sauvegardes
   `pg_dump` plus lourdes, et un CDN devant `/api/v1/media/` sera nécessaire pour la performance en production
   (ENF-02). Les fichiers téléversés mais jamais rattachés à un produit ne sont pas encore purgés (job à prévoir).
2. Les visuels des T-shirts, du hoodie et de la veste de démo sont des visuels provisoires « visuel à venir » :
   seules les photos de polos ont été fournies (`FRONTEND/IMAGES`).
3. Le sélecteur de produits d'une collection (admin) ne liste que les 25 produits les plus récents : à paginer
   quand le catalogue grossira.

## Sprint 0 — fait

### Infrastructure
- Dépôt git (`main`), `.gitignore`, `.editorconfig`, `.env.example`.
- `docker-compose.yml` : PostgreSQL 16, Mailpit (MinIO retiré au Sprint 1 : médias stockés dans PostgreSQL).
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
