# NOT CLASSIC — Dossier de conception (référence développeur)

Version 1.0 — 6 décembre 2026. Diagrammes : voir `uml/`.

## 1. Acteurs

| Acteur | Type | Rôle |
| --- | --- | --- |
| Visiteur | Humain | Navigue, catalogue, page Mindset, Custom Studio, panier |
| Client | Humain (hérite de Visiteur) | Paie, suit ses commandes, sauvegarde ses créations ; compte optionnel |
| Administrateur (`ADMIN`) | Humain | Catalogue, designs, commandes, stocks, promos, contenus, lien WhatsApp, stats |
| Opérateur logistique (`OPERATOR`) | Humain | Commandes, ordres fournisseur, expéditions |
| Prestataire de paiement | Système | Mobile Money (Orange Money, Moov Money) et carte ; webhooks |
| Fournisseur / atelier | Externe | Reçoit et exécute les ordres de fabrication |
| Service de notification | Système | E-mails / messages |

## 2. Exigences fonctionnelles (M = V1 indispensable, S = V1 souhaitable, C = si temps, W = V2)

| ID | Module | Exigence | Prio |
| --- | --- | --- | --- |
| EF-01 | Accueil | Hero plein écran vidéo ou photo de campagne, logo, accroche « NOT EVERYONE IS BUILT TO BE CLASSIC. » | M |
| EF-02 | Accueil | Bouton « EXPLORE THE COLLECTION » vers la boutique | M |
| EF-03 | Accueil | Navigation HOME, SHOP, CUSTOM STUDIO, OUR MINDSET, CONTACT | M |
| EF-04 | Accueil | Blocs dernières collections, pièces exclusives, philosophie | M |
| EF-05 | Accueil | Animations et transitions fluides | S |
| EF-06 | Catalogue | Catégories : T-shirts, polos, hoodies/sweats, vestes | M |
| EF-07 | Catalogue | Éditions limitées et collections spéciales filtrables | M |
| EF-08 | Catalogue | Filtres taille, couleur, prix, disponibilité ; tri | S |
| EF-09 | Fiche produit | Galerie HD face, dos, détails avec zoom | M |
| EF-10 | Fiche produit | Prix, tailles et couleurs disponibles, stock par variante | M |
| EF-11 | Fiche produit | Description, composition, caractéristiques du tissu | M |
| EF-12 | Fiche produit | Guide des tailles par type de vêtement | M |
| EF-13 | Fiche produit | « ADD TO CART » désactivé si variante épuisée | M |
| EF-14 | Studio | Choix du type de vêtement | M |
| EF-15 | Studio | Mannequin homme / femme, changeable | M |
| EF-16 | Studio | Couleur du vêtement | M |
| EF-17 | Studio | Bibliothèque de designs NOT CLASSIC filtrable | M |
| EF-18 | Studio | Placement sur zones autorisées (poitrine, dos, manche…) | M |
| EF-19 | Studio | Rendu actualisé instantanément | M |
| EF-20 | Studio | Vue face / dos | M |
| EF-21 | Studio | Zoom | S |
| EF-22 | Studio | Rendu réaliste (calques ombres/plis) | S |
| EF-23 | Studio | Prix recalculé selon options | M |
| EF-24 | Studio | Choix de taille + ajout au panier | M |
| EF-25 | Studio | Sauvegarde (compte ou lien partageable) | S |
| EF-26 | Studio | Rotation 360° en 3D | W |
| EF-27 | Mindset | Page éditoriale : valeurs, citations, photos, vidéos | M |
| EF-28 | Mindset | Témoignages communauté | C |
| EF-29 | Panier | Vérifier, modifier quantité et taille, supprimer | M |
| EF-30 | Checkout | Adresse de livraison, mode de livraison | M |
| EF-31 | Checkout | Frais de livraison affichés avant paiement, selon zone | M |
| EF-32 | Checkout | Paiement selon pays (Mobile Money BF, carte international) | M |
| EF-33 | Checkout | Codes promo | S |
| EF-34 | Communauté | Page de confirmation personnalisée + bienvenue | M |
| EF-35 | Communauté | Bouton « JOIN NOT CLASSIC MINDSET » vers le lien WhatsApp courant | M |
| EF-36 | Admin | CRUD produits, variantes, prix | M |
| EF-37 | Admin | CRUD designs et zones d'impression | M |
| EF-38 | Admin | Collections et médias | M |
| EF-39 | Admin | Suivi commandes, paiements, livraisons | M |
| EF-40 | Admin | Stocks | M |
| EF-41 | Admin | Promotions et codes | S |
| EF-42 | Admin | Lien du groupe WhatsApp | M |
| EF-43 | Admin | Statistiques de vente | S |
| EF-44 | Admin | Ordres fournisseur | M |
| EF-45 | Notifications | Nouvelle commande, paiement confirmé, expédition | M |
| EF-46 | Transverse | FR / EN | S |
| EF-47 | Transverse | Partage social (Open Graph) | S |

Message de confirmation (EF-34), tel quel :
> You didn't just buy a shirt. You joined a mindset.
> Welcome to NOT CLASSIC MINDSET. Think different. Wear different.

## 3. Exigences non fonctionnelles

| ID | Exigence | Cible |
| --- | --- | --- |
| ENF-01 | Responsive | 375 / 768 / 1280 px, mobile-first |
| ENF-02 | Performance front | LCP < 2,5 s en 4G ; AVIF/WebP ; vidéo hero < 4 Mo + poster ; lazy-loading ; code-splitting par route |
| ENF-03 | Performance API | p95 < 300 ms sur lectures catalogue ; cache HTTP + ETag |
| ENF-04 | SEO | Pré-rendu pages publiques, sitemap.xml, meta, JSON-LD Product, slugs |
| ENF-05 | Paiement | Aucune donnée carte stockée ; page hébergée prestataire ; webhooks signés idempotents |
| ENF-06 | Sécurité | HTTPS, JWT courte durée + refresh, BCrypt, rôles ADMIN/OPERATOR/CUSTOMER, rate limiting, validation, OWASP Top 10 |
| ENF-07 | Données perso | Loi burkinabè n° 001-2021 + RGPD (UE) : consentement, accès, effacement |
| ENF-08 | Administrabilité | 100 % des contenus visibles modifiables en back-office |
| ENF-09 | Évolutivité | Types, zones, catégories paramétrables en base |
| ENF-10 | i18n | UI via i18n ; champs traduisibles en jsonb ; XOF et EUR |
| ENF-11 | Partage social | Open Graph + Twitter Cards par produit et création |
| ENF-12 | Accessibilité | WCAG AA, `prefers-reduced-motion` |
| ENF-13 | Qualité | Couverture domaine > 70 %, CI GitHub Actions, OpenAPI généré |

## 4. Règles de gestion

- RG-01 : une `cart_item` / `order_item` référence exactement une `product_variant` OU une `customization`.
- RG-02 : prix Studio = `garment_type.custom_base_price + Σ print_zone.extra_price + Σ design.extra_price (si premium)`, calculé serveur.
- RG-03 : un design n'est plaçable que sur une zone compatible (`design_zone`) et dans les limites de la zone (coordonnées relatives 0..1).
- RG-04 : une customization commandée est `locked` ; la modifier crée une nouvelle customization.
- RG-05 : stock réservé 15 min à la création de commande ; décrémenté au paiement confirmé ; libéré à expiration/annulation ; réintégré au remboursement d'un article standard.
- RG-06 : une commande peut avoir plusieurs paiements (tentatives), un seul `CONFIRME` (index unique partiel).
- RG-07 : la commande stocke des instantanés (adresse, nom produit, taille, couleur, prix unitaire).
- RG-08 : moyens de paiement filtrés par pays de livraison ; frais de livraison par `shipping_zone` / `shipping_method` (gratuit au-dessus de `free_above` si défini).
- RG-09 : code promo valide si actif, dans sa période, sous `max_uses`, et sous-total ≥ `min_order_amount` ; `used_count` incrémenté au paiement confirmé.
- RG-10 : numéro de commande lisible : `NC-AAAAMMJJ-XXXX`.

## 5. Cas d'utilisation clés

### UC6 — Personnaliser un vêtement
1. Afficher les types personnalisables. 2. Choix du type. 3. Chargement mannequins, couleurs, zones.
4. Choix mannequin + couleur, rendu mis à jour. 5. Sélection d'un design dans la bibliothèque.
6. Choix de zone ; design placé, redimensionnable dans la zone. 7. Prix recalculé (serveur). 8. Bascule face/dos, zoom.
9. Choix taille, ADD TO CART. 10. Validation serveur, stockage des aperçus PNG, ajout au panier.
Alternatives : zone incompatible grisée ; 2e design sur autre zone (prix +) ; taille épuisée ; « Sauvegarder » → lien partageable.

### UC10 — Payer
1. Moyens de paiement du pays. 2. Choix (ex. Orange Money). 3. Création transaction + redirection page prestataire.
4. Validation client. 5. Webhook : vérif signature + montant + appel serveur à serveur. 6. Paiement CONFIRME, commande PAYEE, stock décrémenté.
7. Page de confirmation (polling statut toutes les 3 s).
Alternatives : refus/expiration (15 min) → réessayer ; webhook en double → idempotent ; paiement à la livraison → commande CONFIRMEE.

### UC11 — Rejoindre NOT CLASSIC MINDSET
Page de confirmation → bouton JOIN → `POST /community/join` trace l'événement et renvoie l'URL lue dans `site_setting` → ouverture WhatsApp. Lien aussi dans l'e-mail de confirmation.

## 6. Contrat API REST (`/api/v1`)

Conventions : JSON ; pagination `?page=0&size=20&sort=createdAt,desc` ; langue via `Accept-Language` ;
erreurs `application/problem+json` ; montants `{ "amount": 15000, "currency": "XOF" }` ; OpenAPI sur `/swagger-ui`.

| Méthode | Route | Accès | Rôle |
| --- | --- | --- | --- |
| POST | /auth/register, /auth/login, /auth/refresh | Public | Auth JWT |
| GET | /catalog/categories | Public | Catégories |
| GET | /catalog/collections, /catalog/collections/{slug} | Public | Collections |
| GET | /catalog/products?category=&collection=&color=&size=&minPrice=&maxPrice= | Public | Liste filtrée |
| GET | /catalog/products/{slug} | Public | Fiche produit complète |
| GET | /home | Public | Contenu agrégé accueil |
| GET | /studio/garment-types | Public | Types personnalisables |
| GET | /studio/garment-types/{id}/config | Public | Mockups, zones, couleurs, prix de base |
| GET | /designs?zone=&tag= | Public | Bibliothèque |
| POST | /studio/quote | Public | Prix d'une configuration |
| POST | /customizations | Public | Fige une création |
| GET | /customizations/{shareToken} | Public | Création partagée |
| GET | /me/customizations | Client | Créations sauvegardées |
| GET, POST, PATCH, DELETE | /cart, /cart/items, /cart/items/{id} | Public (jeton panier) | Panier |
| POST | /checkout/shipping-options | Public | Modes + frais selon adresse |
| POST | /checkout/promo/validate | Public | Code promo |
| POST | /orders | Public | Création commande |
| POST | /orders/{number}/payments | Jeton commande | Initie paiement, renvoie paymentUrl |
| GET | /orders/{number}/status | Jeton commande | Statut (polling) |
| GET | /orders/{number}/confirmation | Jeton commande | Récap + lien WhatsApp |
| POST | /community/join | Jeton commande | Trace le clic, renvoie l'URL |
| GET | /me/orders | Client | Historique |
| POST | /webhooks/payments/{provider} | Signature prestataire | Notification paiement |
| GET | /content/mindset | Public | Page Mindset |
| POST | /contact | Public | Formulaire contact |
| CRUD | /admin/products, /admin/products/{id}/variants, /admin/products/{id}/media | ADMIN | Catalogue |
| CRUD | /admin/collections, /admin/categories | ADMIN | Collections |
| CRUD | /admin/garment-types, /admin/print-zones, /admin/mockups, /admin/designs | ADMIN | Studio |
| POST | /admin/media | ADMIN | Upload |
| GET, PATCH | /admin/orders, /admin/orders/{id}/status | ADMIN, OPERATOR | Commandes |
| GET | /admin/payments | ADMIN | Paiements |
| POST, PATCH | /admin/orders/{id}/shipment | ADMIN, OPERATOR | Expédition |
| GET, PATCH | /admin/stock, /admin/stock/{variantId} | ADMIN | Stocks |
| CRUD | /admin/promo-codes | ADMIN | Promotions |
| CRUD | /admin/supplier-orders, /admin/suppliers | ADMIN, OPERATOR | Fournisseur |
| CRUD | /admin/shipping-zones, /admin/shipping-methods | ADMIN | Livraison |
| GET, PUT | /admin/settings/{key} | ADMIN | Paramètres (lien WhatsApp…) |
| GET | /admin/stats/sales?from=&to= | ADMIN | Statistiques |

Exemple :

```json
POST /api/v1/customizations
{
  "garmentTypeId": 3,
  "colorId": 1,
  "sizeId": 4,
  "mannequin": "FEMALE",
  "placements": [
    { "designId": 12, "zoneCode": "BACK", "scale": 0.8, "offsetX": 0.0, "offsetY": -0.05, "rotation": 0 },
    { "designId": 7, "zoneCode": "CHEST_LEFT", "scale": 1.0, "offsetX": 0, "offsetY": 0, "rotation": 0 }
  ],
  "previewFront": "data:image/png;base64,...",
  "previewBack": "data:image/png;base64,...",
  "save": true
}
-> 201 { "id": "b8e1...", "shareToken": "nc-7Kx2Qa", "price": { "amount": 22000, "currency": "XOF" } }
```

## 7. Schéma PostgreSQL

38 tables (relations dans `uml/13-modele-physique-postgresql.mmd`, contraintes dans `uml/contraintes-postgresql.sql`) :
`category`, `collection`, `collection_product`, `color`, `size`, `size_guide`, `garment_type`, `garment_type_color`,
`product`, `product_variant`, `product_media`, `stock_movement`, `mockup_template`, `print_zone`, `design`, `design_zone`,
`customization`, `design_placement`, `app_user`, `refresh_token`, `address`, `cart`, `cart_item`, `customer_order`,
`order_item`, `payment`, `shipping_zone`, `shipping_method`, `shipment`, `promo_code`, `supplier`, `supplier_order`,
`supplier_order_item`, `notification`, `site_setting`, `community_join_event`, `mindset_block`, `testimonial`.

Conventions : `snake_case` ; PK `bigint generated always as identity` (UUID pour `cart` et `customization`) ;
montants `*_minor bigint` + `currency char(3)` ; textes traduisibles `jsonb` ; dates `timestamptz` ;
colonnes `created_at`, `updated_at` sur toutes les tables métier.
