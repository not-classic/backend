# NOT CLASSIC — Avancement

Dernière mise à jour : 9 décembre 2026.

## Itération du 11 décembre 2026 — site bilingue en direct, loader réel, mannequins 3D, nouvelles pièces

**Fait**
- i18n : menu, slogans et EF-34 traduits ; bascule FR/EN sans rechargement ni squelette ; panier, erreurs API, titres et `<html lang>`.
- `V12` : `product.composition` et `design.name` en jsonb ; réglages publics `contact.*`. `V12_1` (démo) : 8 produits, zones, calques 2D.
- Loader (`index.html` + `app/loader.ts`) : étapes pondérées (code, polices, données, visuel), 4,5 s maximum ; animations d'entrée
  synchronisées avec son ouverture ; préchargement des pages au survol et au repos (`app/pages.ts`).
- Studio : mannequins 3D homme / femme (t-shirt, polo, hoodie), angles, plan en pied, design déplaçable sur le vêtement.
- Accueil : fenêtre qui s'ouvre au scroll, panneaux empilés, mannequin piloté par le scroll. Pages MENTALITÉ et CONTACT complètes.
- Corrigés au passage : défilement horizontal des pièces exclusives (jamais actif), fond du menu mobile, badges sur photo claire.

**À confirmer par le client** : noms, prix, stocks et composition des nouvelles pièces ; photos en plus haute définition pour le
blouson et les hoodies (recadrages de 370 à 560 px de large).

## Sprint en cours

**Sprint 3 — Panier, checkout, paiement : fait avec le prestataire simulé.** Reste au Sprint 3 : passerelles réelles
Mobile Money (CinetPay) et Stripe, à brancher dès réception des clés sandbox. Prochain : Sprint 4.

## Paiements validés à la main — fait (9 décembre 2026)

Décision client : **aucune API de paiement pour l'instant** (intégration reportée à une mise à jour). Supprimés :
FedaPay (service, passerelle, webhooks, `/api/payments/*`, widget Checkout.js), prestataire simulé et son simulateur,
interface `PaymentGateway`, configuration `fedapay.*` / `notclassic.payment.*` (remplacée par `notclassic.site-url`).
Les sections FedaPay ci-dessous sont conservées pour l'historique.

- **Articles** : paiement à la livraison uniquement, dans tout le Burkina (migration `V11` : villes non restreintes,
  transport en gare payable au retrait). Orange Money / Moov Money affichés « Bientôt disponible ». International :
  pas de moyen de paiement pour l'instant (message au checkout). Au back-office, **« Paiement reçu »**
  (`POST /admin/orders/{id}/payment-received`, ADMIN / OPERATOR) puis **« Livrée »** ; transitions ajoutées
  CONFIRMEE → PAYEE / LIVREE et PAYEE → LIVREE.
- **Billets** : la commande est une **réservation** (`MOBILE_MONEY_TRANSFER`) : places retenues, billets `RESERVED`
  (QR de réservation, entrée refusée), e-mail `TICKETS_RESERVED` avec le numéro de transfert (`payment.transfer.number`,
  +226 64 28 72 23 par défaut) et un lien WhatsApp pour la preuve. L'admin valide « Paiement reçu » : billets `VALID`
  (même QR), e-mail des billets. Réservation non payée annulée après `tickets.reservation.hours` (48 h) : places libérées.
- Tests : `CheckoutIT` et `TicketsIT` réécrits (paiement à la livraison, validation, réservation, expiration).
- Accueil : cartes « Dernières collections » réalignées (décalage de la carte centrale retiré).

## FedaPay (Mobile Money Burkina Faso) — fait (9 décembre 2026)

- ``FedaPayService`` (RestClient, ``Authorization: Bearer``) : ``POST /transactions`` (montant entier XOF, ``currency.iso``,
  ``callback_url``, ``customer`` avec ``phone_number.country = bf``) puis ``POST /transactions/{id}/token`` (lien de paiement) ;
  ``GET /transactions/{id}`` (statut officiel). ``FedaPayGateway`` branche FedaPay sur l'interface ``PaymentGateway``
  (``PAYMENT_MOBILE_MONEY_PROVIDER=fedapay``) : Orange Money, Moov Money et **Wave** (nouveau moyen) passent par FedaPay.
- Endpoints : ``POST /api/payments/init`` (jeton commande), ``POST /api/payments/webhook`` (signature HMAC SHA-256
  ``X-FedaPay-Signature`` si ``fedapay.webhook-secret`` est renseigné, statut toujours revérifié par ``GET /transactions/{id}``,
  montant contrôlé, idempotent), ``GET /api/payments/callback`` (retour du client : revérifie puis redirige vers
  ``/commande/{numéro}``). Ces trois routes seulement sont publiques ; CSRF était déjà désactivé pour toute l'API (JWT sans cookie).
- La transaction FedaPay est rattachée à la commande dans ``payment`` (``provider = fedapay``, ``provider_reference`` =
  identifiant FedaPay, unique) ; statut exposé PENDING / PAID / FAILED / CANCELED (nouveau statut ``ANNULE``, migration ``V9``).
- Configuration : ``fedapay.*`` (``application.yml``), secrets dans ``BACKEND/.env`` (ignoré par Git, chargé par
  ``spring.config.import``), modèle ``BACKEND/.env.example``.
- Tests : ``FedaPayServiceTest`` (requêtes HTTP exactes), ``FedaPaySignatureTest``, ``FedaPayPaymentIT`` (approved,
  double vérification, idempotence, declined, canceled, montant falsifié, callback, accès).
- **Opérateurs** : FedaPay n'encaisse au Burkina que Orange et Moov (docs.fedapay.com/en/payment-methods) ; Wave est
  désactivé par défaut via le réglage `payment.mobile-money.methods` (migration `V10`). Les opérateurs affichés sur la page /
  le widget FedaPay dépendent du compte marchand (tableau de bord > Préférences > Méthodes de paiement), pas de l'API.
- **Widget Checkout.js** (clé publique `VITE_FEDAPAY_PUBLIC_KEY` dans `FRONTEND/.env.local`) : ouvert sur la transaction créée
  par le serveur (`transaction.id`) ; sinon redirection vers la page hébergée. Le suivi de commande revérifie auprès de FedaPay
  un paiement en attente (au plus toutes les 5 s), sans dépendre du webhook ni du retour navigateur.
- Badges des moyens de paiement dessinés (logos de marques non reproduits : FedaPay interdit la reproduction de son logo sans
  accord écrit) ; un logo officiel déposé dans `FRONTEND/public/payment/<orange-money|moov-money|wave|card|cash>.svg` les remplace.
- Écart : chemins ``/api/payments/*`` hors ``/api/v1`` (demandés explicitement) ; le même traitement reste disponible sous
  ``/api/v1/orders/{n}/payments`` et ``/api/v1/webhooks/payments/fedapay``.

## Billets OUR EVENTS et e-mails — fait (9 décembre 2026)

- **Parcours séparés** : commande d'articles (``POST /orders``, livraison) et commande de billets (``POST /checkout/tickets/quote``,
  ``POST /orders/tickets`` : sans adresse ni livraison, jamais de paiement à la livraison). ``customer_order.kind``
  (MERCHANDISE | TICKETS), ``shipping_method_id`` facultatif pour les billets. Le panier affiche deux sections, deux boutons.
- **Billets nominatifs** (table ``ticket``, migration ``V8``) : un par place, émis dans la transaction du paiement confirmé
  (``OrderPaidEvent``), identifiant ``NCT-XXXX-XXXX`` et QR code ``NCT1:<code>:<HMAC-SHA256 tronqué>`` (clé
  ``TICKET_SIGNING_SECRET``, obligatoire en prod ; la signature n'est jamais stockée). QR PNG généré serveur (ZXing).
  ``GET /orders/{n}/tickets`` (jeton commande ou propriétaire), ``GET /me/tickets`` (espace client). Annulés au remboursement.
- **Contrôle à l'entrée** : ``POST /admin/tickets/verify`` (VALID, ALREADY_USED, CANCELLED, FORGED, UNKNOWN ; identifiant saisi
  ou QR signé), ``POST /admin/tickets/check-in`` (une seule entrée, verrou ligne), ``GET /admin/events/{id}/tickets``.
  Back-office « Contrôle billets » : scan caméra (BarcodeDetector natif, sinon jsQR) ou saisie ; liste des billets dans la fiche événement.
- **E-mails réels par SMTP** (Mailpit en dev) : module ``notification`` (Thymeleaf ``templates/mail``), envoyés après
  validation de la transaction, en asynchrone, tracés dans ``notification`` (un par commande et par type), réessayés toutes
  les 5 min (5 tentatives) : billets avec QR codes en ligne (``TICKETS_ISSUED``), commande payée (``PAYMENT_CONFIRMED``),
  commande à la livraison (``ORDER_CREATED``), expédition (``ORDER_SHIPPED``), alerte équipe (``ADMIN_NEW_ORDER``,
  destinataire ``admin.notification.email``). FR / EN selon la langue de la commande.
- Tests : ``TicketsIT`` (GreenMail : e-mail des billets et QR en ligne, contrôle, double entrée refusée, QR falsifié,
  remboursement), ``OrderTest`` (articles et billets jamais mélangés). Vérifié dans le navigateur, scan compris (caméra simulée).

## Sprint 3 — fait (9 décembre 2026)

### Backend
- Migration `V7__checkout.sql` : zones / modes de livraison par défaut (Ouagadougou coursier 1 500 F, offert dès 50 000 F,
  paiement à la livraison ; Burkina 3 000 F ; international 35 €), `order_item.image_url`, réglages
  `checkout.xof.countries` (UEMOA facturée en F CFA) et `payment.mobile-money.countries`.
- `shipping` : résolution de la zone la plus spécifique (ville > pays > monde), frais convertis dans la devise de la commande,
  gratuité au-dessus d'un seuil ; expéditions (`shipment`) ; admin `/admin/shipping-zones`, `/admin/shipping-methods`.
- `promotion` : `PromoCode` (RG-09 : actif, période, plafond, minimum), remise plafonnée au sous-total, utilisation comptée
  au paiement confirmé (verrou ligne) ; admin `/admin/promo-codes`.
- `ordering` : `POST /checkout/quote` (prix recalculés, livraison, promo, moyens de paiement), `POST /orders` (réservation
  stock + places 15 min sous verrou ligne, numéro `NC-AAAAMMJJ-XXXX`, jeton invité haché, en-tête `X-Order-Token`),
  `GET /orders/{n}/confirmation` (lien WhatsApp une fois la commande ferme), `/me/orders`, machine à états
  `Order.transitionTo()` (409), job d'expiration chaque minute, admin `/admin/orders` (recherche, détail, transitions
  avec effets de stock, expédition). Événements `OrderPaidEvent`, `OrderConfirmedEvent`, `OrderCancelledEvent`,
  `OrderShippedEvent`, `OrderDeliveredEvent`, `OrderRefundedEvent`.
- API publiques ajoutées aux modules existants : `StockService` (catalogue), `CustomizationService.lockForOrder` (Studio,
  RG-04), `TicketingService` (événements).
- `payment` : `PaymentGateway` + `PaymentGatewayResolver` (prestataire par famille : `mobile-money-provider`,
  `card-provider`), `FakePaymentGateway` (profils non-prod : page simulée, notification HMAC-SHA256, état redemandé
  serveur à serveur), `POST /orders/{n}/payments`, `GET /orders/{n}/status`, `POST /webhooks/payments/{provider}`
  (signature, idempotence par `provider_reference`, contrôle du montant), paiement à la livraison (commande CONFIRMEE,
  encaissé à la livraison), admin `/admin/payments` et `/admin/orders/{id}/payments`.
- Tests : `OrderTest` (machine à états), `PromoCodeTest`, `CurrencyConverterTest`, `CheckoutIT` (devis BF / international,
  commande, refus puis paiement, webhook invalide / rejoué, stock et billets, paiement à la livraison, expiration, client connecté).

### Frontend
- `/checkout` (coordonnées, adresse, livraison, code promo, moyen de paiement selon le pays, récapitulatif serveur),
  `/paiement/simulateur/:ref` (prestataire simulé, dev), `/commande/:number` (suivi toutes les 3 s, message EF-34,
  bouton JOIN NOT CLASSIC MINDSET, nouvelle tentative après refus), « Mes commandes » dans le compte.
- Back-office : Commandes (liste, filtre, détail, transitions, expédition, paiements), Codes promo, Livraison.

### Écarts du Sprint 3
- **Panier serveur non implémenté** : le panier reste local (navigateur) et `/checkout/quote` le valide intégralement ;
  les endpoints `/cart`, `/checkout/shipping-options` et `/checkout/promo/validate` sont couverts par `/checkout/quote`.
- Transition ajoutée : `CONFIRMEE → ANNULEE` (commande à la livraison refusée). PAYEE / CONFIRMEE ne sont jamais posés à la main.
- Paiement reçu après expiration de la réservation : paiement marqué ECHOUE « PAID_AFTER_ORDER_CLOSED: refund required »
  (remboursement manuel). Le remboursement chez le prestataire reste manuel.
- Le prestataire simulé garde son état en mémoire : un redémarrage de l'API oublie les paiements simulés en cours.

## Itération expérience — fait (9 décembre 2026)

- **Correctif back-office** : « Chargement… » infini après rechargement (l'effet de garde annulait la fin de la
  restauration de session). Reproduit et vérifié dans un navigateur.
- **Tableau de bord admin** (`analytics`, `GET /admin/stats/dashboard?days=`, `GET /admin/stats/sales?from=&to=`) :
  CA, commandes, panier moyen, créations, nouveaux clients, adhésions MINDSET (vs période précédente), valeur du
  stock, commandes en attente ; CA et créations par jour ; classements (designs, zones, vêtements, produits, statuts) ;
  alertes de stock ; récapitulatif catalogue et médias ; dernières créations. Front : graphiques SVG maison selon la
  méthode dataviz (palette validée par script : série `#338ced` sur `#1c1c1c`, statuts avec icône + libellé,
  survol, vue tableau, animations désactivées si mouvement réduit). Page d'accueil du back-office.
- **Connexion client sans mot de passe** : `POST /auth/oauth/{google|apple}` (jeton d'identité vérifié par les clés
  publiques JWKS : signature, émetteur, audience, expiration, nonce), `GET /auth/providers`, `GET /me` ; compte créé
  au premier passage (sans mot de passe), rattachement au compte client de même e-mail vérifié, **jamais** à un
  compte ADMIN/OPERATOR. Front : page `/compte` (Google, Apple, e-mail), profil et créations sauvegardées, **bouton
  compte dans le header** (initiale du client connecté).
- **Studio 3D** (React Three Fiber, chargé à la demande) : bascule 2D/3D, rotation 360° automatique puis libre,
  zoom, éclairage studio local, tissu physique, ombre portée ; designs projetés (decals) depuis la composition 2D ;
  mannequin procédural H/F calé sur la géométrie des mockups ; **import de modèles GLB** par vêtement en back-office
  (`garment_model`, `/admin/garment-models/{id}`, médias GLB jusqu'à 25 Mo, matériau teinté, boîtes de projection).
- **Motion design** : loader immersif au logo (CSS pur dans `index.html`, chargement complet uniquement), défilement
  fluide (Lenis), transitions de page en rideau, titres révélés mot à mot, manifeste qui s'allume au scroll, bandeau
  typographique sensible à la vitesse de défilement, parallaxes et révélations en rideau, exclusivités en défilement
  horizontal épinglé (desktop), teaser Studio, signature géante au pied de page, barre de progression, curseur de
  marque (souris uniquement). Tout est neutralisé avec `prefers-reduced-motion`.
- **OUR EVENTS** (ajout client, hors conception initiale) : module `events` (`Event`, `TicketTier` avec jauge vendus / réservés, verrou optimiste, fenêtre de vente, article NOT CLASSIC inclus référencé par id produit via `CatalogQueryService`), migration `V6__events.sql` (tables `event`, `event_ticket_tier` ; contrainte de ligne panier / commande étendue : variante, création OU billet). API publique `/api/v1/events`, back-office `/api/v1/admin/events` (+ catégories de billets). Front : entrée OUR EVENTS dans le menu, pages `/events` et `/events/:slug` (choix de la taille de l'article inclus, ajout au panier), back-office « Événements ». La vente réelle des billets (réservation, paiement, billet par e-mail) arrive avec le Sprint 3.
- **Tableau de bord** : bloc OUR EVENTS ; données de démo `V6_1` (dev uniquement) : 72 commandes, 28 clients, 34 créations Studio et 3 événements sur 60 jours, pour que le tableau de bord soit démontrable avant le Sprint 3.
- **Connexion Google / Apple** : boutons toujours visibles avec leurs logos ; sans identifiant client configuré, un message indique que la connexion arrive bientôt.
- **Panier accessible** : bouton « PANIER (n) » du header cliquable (tiroir latéral, aussi sur mobile), ouverture automatique après chaque ajout (fiche produit, Custom Studio), page `/panier` (quantités − / +, retrait, sous-total, état vide). Toujours local au navigateur ; « Passer commande » s'active au Sprint 3 (checkout + paiement).
- Migration `V5__social_login_and_3d.sql` (identités externes, mot de passe facultatif, modèles 3D, médias GLB).
- Tests : 71 unitaires + 41 d'intégration (vérification cryptographique des jetons avec une clé RSA locale,
  parcours de connexion sociale, tableau de bord sur la démo). Vérification visuelle complète dans Edge.

### Écarts et points d'attention
| Sujet | Décision | Raison |
| --- | --- | --- |
| Stack | Ajout de Three.js 0.171, @react-three/fiber 8, @react-three/drei 9, Lenis | Demande client (3D, motion) ; versions compatibles React 18 |
| 3D « hyper réaliste » | Moteur + import GLB ; mannequin procédural en attendant | Le réalisme dépend d'un modèle 3D professionnel à fournir |
| Module `analytics` | Requêtes SQL en lecture seule sur les tables des autres modules | Côté lecture (reporting) : aucune écriture, aucun repository étranger |
| Comptes sociaux | `password_hash` nullable ; jamais de rattachement automatique d'un compte du personnel | Sécurité du back-office |
| Google / Apple | Code complet ; à activer avec `GOOGLE_CLIENT_ID`, `APPLE_CLIENT_ID`, `APPLE_REDIRECT_URI` | Identifiants propres au client (Apple : compte développeur payant) |
| Poids | Bundle principal ≈ 167 Ko gzip ; 3D ≈ 261 Ko gzip téléchargés seulement au clic « 3D » | À surveiller pour le LCP (Sprint 5) |
| Dépendance | Avertissement npm `three-mesh-bvh` (sous-dépendance de drei, non utilisée) | Sans impact ; à revoir lors d'une montée de version |

## Sprint 2 — fait

### Backend
- **`studio`** : `MockupTemplate` (calques base / masque / ombres par mannequin et vue), `PrintZone`, `Design`
  (+ compatibilités `design_zone`), `Customization` (UUID, figée, `lock()` prêt pour la commande — RG-04),
  `DesignPlacement`. Les types de vêtement, couleurs et tailles du catalogue sont référencés **par identifiant** et
  lus via le service public `GarmentTypeQueryService` (aucun accès aux entités / repositories de `catalog`).
- Règles pures testées : `StudioPricing` (RG-02 : base + zones + designs premium) et `PlacementBounds` (RG-03 : le
  design, rotation comprise, reste dans sa zone ; calcul en pixels du mockup), dupliquée à l'identique dans
  `FRONTEND/src/studio/geometry.ts`.
- API : `GET /studio/garment-types`, `GET /studio/garment-types/{id}/config`, `GET /designs?zone=&garmentTypeId=&tag=`,
  `POST /studio/quote`, `POST /customizations` (aperçus PNG stockés dans PostgreSQL via `media`, prix **toujours
  recalculé**, jeton de partage `nc-xxxxxxxxxx` si `save=true`, rattachée au client connecté),
  `GET /customizations/{shareToken}`, `GET /me/customizations`.
- Validation serveur : type personnalisable, couleur et taille proposées (tailles du guide), designs actifs,
  zone existante et compatible, une seule fois par zone, bornes géométriques ; codes d'erreur `studio.*` (422).
- Admin : `/admin/garment-types` (prix de base, personnalisable, couleurs), `/admin/print-zones`, `/admin/mockups`,
  `/admin/designs` (zones compatibles, archivage, suppression refusée si utilisé).
- Sécurité : `POST /customizations` limité à 20 requêtes / 10 min / IP (écrit deux images en base) ;
  cache HTTP + ETag sur `/studio/*` et `/designs`.
- Démo `db/demo/V4_1__seed_studio_demo.sql` : 12 mockups (T-shirt, polo, hoodie × homme/femme × face/dos),
  14 zones, 7 designs NOT CLASSIC et leurs compatibilités. Visuels générés par `FRONTEND/scripts/generate_studio_demo.py`.
- Tests : 66 unitaires + 35 d'intégration (Studio de bout en bout sur la vraie démo, admin Studio sur base vierge).

### Frontend
- Page **CUSTOM STUDIO** (Konva, chargé uniquement sur `/studio`) : choix du vêtement (vignettes composées en CSS),
  mannequin H/F, couleur, vue face/dos, zoom 100–250 % avec déplacement, zones (incompatibles grisées dans la
  bibliothèque), designs filtrables par étiquette, glisser **borné à la zone**, échelle et rotation, déplacement fin
  au clavier (flèches, Suppr), prix serveur détaillé (anti-rebond 300 ms), taille, ADD TO CART (export PNG face + dos
  hors écran), « Sauvegarder et partager » (lien `/studio?c=…`, réouverture à l'identique).
- Rendu « réaliste » : couleur découpée par le masque (`destination-in`), plis et ombres en `multiply` par-dessus
  couleur et designs, fond studio clair (le noir reste lisible).
- Panier local étendu aux créations (clé `c:<uuid>`), migration du stockage local v0 → v1.
- Back-office : **Studio — vêtements** (prix, couleurs, 4 emplacements de mockups avec téléversement, zones avec
  aperçu sur le mockup) et **Studio — designs** (PNG, étiquettes, premium, statut, zones compatibles par vêtement).
- Vérifié dans un vrai navigateur (Edge piloté par Playwright) : rendu, glisser borné, devis 23 000 F CFA attendu,
  création 201 avec aperçus, panier, lien de partage rouvert à l'identique, mobile 390 px, aucune erreur console.

### Écarts et précisions du Sprint 2
| Sujet | Décision | Raison |
| --- | --- | --- |
| Placement | Repère relatif à la zone : design « contenu » à l'échelle 1, `scale` ∈ [0,05 ; 1], décalage du centre, rotation ±180° | Contrainte RG-03 vérifiable à l'identique des deux côtés |
| Réponse `POST /customizations` | Création complète (id, shareToken, placements, aperçus, prix…) | Sur-ensemble du contrat (id, shareToken, price) |
| Zones qui se chevauchent | Autorisées (ex. poitrine et cœur sur le T-shirt) | Choix laissé à l'admin ; à interdire si le client le souhaite |
| Mockups de démo | Générés (mannequin stylisé), clairement provisoires | Aucun mockup photo fourni ; remplaçables en back-office |
| Migrations de démo | Versions décimales (`V4_1`) | Ne jamais occuper un numéro entier nécessaire au schéma |
| Proxy de dev | `VITE_API_PROXY` surcharge la cible `/api` (défaut `http://localhost:8080`) | Lancer une seconde API sur un autre port |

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
