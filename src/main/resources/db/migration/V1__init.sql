-- =====================================================================================
-- NOT CLASSIC — V1 : schéma complet (38 tables)
-- Sources : docs/uml/13-modele-physique-postgresql.mmd, docs/uml/0[2-4]-classes-*.mmd,
--           docs/uml/contraintes-postgresql.sql, docs/dossier-conception.md §4 et §7.
-- Conventions : snake_case ; PK bigint identity (UUID pour cart et customization) ;
--   montants *_minor bigint + currency char(3) ; textes traduisibles jsonb {"fr","en"} ;
--   dates timestamptz ; created_at / updated_at sur les tables métier.
-- Valeurs d'énumération : celles des diagrammes d'états (en français pour commande/paiement).
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- Sécurité / comptes
-- -------------------------------------------------------------------------------------
CREATE TABLE app_user (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email             varchar(254) NOT NULL,
    password_hash     varchar(100) NOT NULL,
    first_name        varchar(100),
    last_name         varchar(100),
    phone             varchar(30),
    role              varchar(20)  NOT NULL DEFAULT 'CUSTOMER',
    locale            varchar(5)   NOT NULL DEFAULT 'fr',
    enabled           boolean      NOT NULL DEFAULT true,
    marketing_consent boolean      NOT NULL DEFAULT false,
    consent_at        timestamptz,
    last_login_at     timestamptz,
    deleted_at        timestamptz,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_app_user_role   CHECK (role IN ('ADMIN', 'OPERATOR', 'CUSTOMER')),
    CONSTRAINT chk_app_user_locale CHECK (locale IN ('fr', 'en'))
);
CREATE UNIQUE INDEX uq_app_user_email ON app_user (lower(email));

CREATE TABLE refresh_token (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint      NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash  char(64)    NOT NULL UNIQUE,          -- SHA-256 hex, jamais le jeton en clair
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_token_user ON refresh_token (user_id);

CREATE TABLE address (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      bigint       NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    label        varchar(60),
    full_name    varchar(200) NOT NULL,
    phone        varchar(30)  NOT NULL,
    line1        varchar(255) NOT NULL,
    line2        varchar(255),
    city         varchar(120) NOT NULL,
    region       varchar(120),
    country_code char(2)      NOT NULL,
    postal_code  varchar(20),
    is_default   boolean      NOT NULL DEFAULT false,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_address_country CHECK (country_code ~ '^[A-Z]{2}$')
);
CREATE INDEX idx_address_user ON address (user_id);

-- -------------------------------------------------------------------------------------
-- Catalogue
-- -------------------------------------------------------------------------------------
CREATE TABLE category (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug       varchar(120) NOT NULL UNIQUE,
    name       jsonb        NOT NULL,
    position   integer      NOT NULL DEFAULT 0,
    active     boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_category_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

CREATE TABLE collection (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug            varchar(120) NOT NULL UNIQUE,
    name            jsonb        NOT NULL,
    description     jsonb,
    type            varchar(20)  NOT NULL DEFAULT 'STANDARD',
    launch_date     date,
    end_date        date,
    featured        boolean      NOT NULL DEFAULT false,
    cover_media_url text,
    position        integer      NOT NULL DEFAULT 0,
    active          boolean      NOT NULL DEFAULT true,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_collection_slug  CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT chk_collection_type  CHECK (type IN ('STANDARD', 'LIMITED_EDITION', 'SPECIAL')),
    CONSTRAINT chk_collection_dates CHECK (end_date IS NULL OR launch_date IS NULL OR end_date >= launch_date)
);

CREATE TABLE color (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code       varchar(40) NOT NULL UNIQUE,
    name       jsonb       NOT NULL,
    hex_code   char(7)     NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_color_hex CHECK (hex_code ~ '^#[0-9A-Fa-f]{6}$')
);

CREATE TABLE size (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    label      varchar(10) NOT NULL UNIQUE,
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE garment_type (
    id                      bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                    varchar(40) NOT NULL UNIQUE,
    name                    jsonb       NOT NULL,
    custom_base_price_minor bigint      NOT NULL DEFAULT 0,
    currency                char(3)     NOT NULL DEFAULT 'XOF',
    customizable            boolean     NOT NULL DEFAULT false,
    position                integer     NOT NULL DEFAULT 0,
    active                  boolean     NOT NULL DEFAULT true,
    created_at              timestamptz NOT NULL DEFAULT now(),
    updated_at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_garment_type_price    CHECK (custom_base_price_minor >= 0),
    CONSTRAINT chk_garment_type_currency CHECK (currency IN ('XOF', 'EUR'))
);

CREATE TABLE size_guide (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    garment_type_id bigint      NOT NULL UNIQUE REFERENCES garment_type (id) ON DELETE CASCADE,
    measurements    jsonb       NOT NULL,   -- {"unit":"cm","columns":[...],"rows":{"M":{...}}}
    note            jsonb,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE garment_type_color (
    garment_type_id bigint NOT NULL REFERENCES garment_type (id) ON DELETE CASCADE,
    color_id        bigint NOT NULL REFERENCES color (id) ON DELETE RESTRICT,
    PRIMARY KEY (garment_type_id, color_id)
);

CREATE TABLE product (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug             varchar(160) NOT NULL UNIQUE,
    name             jsonb        NOT NULL,
    description      jsonb,
    composition      text,
    fabric_details   jsonb,
    base_price_minor bigint       NOT NULL,
    currency         char(3)      NOT NULL DEFAULT 'XOF',
    status           varchar(20)  NOT NULL DEFAULT 'DRAFT',
    exclusive        boolean      NOT NULL DEFAULT false,
    category_id      bigint       NOT NULL REFERENCES category (id) ON DELETE RESTRICT,
    garment_type_id  bigint       NOT NULL REFERENCES garment_type (id) ON DELETE RESTRICT,
    published_at     timestamptz,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_product_slug     CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT chk_product_price    CHECK (base_price_minor >= 0),
    CONSTRAINT chk_product_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT chk_product_status   CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED'))
);
CREATE INDEX idx_product_status_category ON product (status, category_id);
CREATE INDEX idx_product_garment_type ON product (garment_type_id);

CREATE TABLE collection_product (
    collection_id bigint  NOT NULL REFERENCES collection (id) ON DELETE CASCADE,
    product_id    bigint  NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    position      integer NOT NULL DEFAULT 0,
    PRIMARY KEY (collection_id, product_id)
);
CREATE INDEX idx_collection_product_product ON collection_product (product_id);

CREATE TABLE product_variant (
    id                   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku                  varchar(64) NOT NULL UNIQUE,
    product_id           bigint      NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    color_id             bigint      NOT NULL REFERENCES color (id) ON DELETE RESTRICT,
    size_id              bigint      NOT NULL REFERENCES size (id) ON DELETE RESTRICT,
    price_override_minor bigint,
    stock_quantity       integer     NOT NULL DEFAULT 0,
    reserved_quantity    integer     NOT NULL DEFAULT 0,
    low_stock_threshold  integer     NOT NULL DEFAULT 3,
    active               boolean     NOT NULL DEFAULT true,
    version              integer     NOT NULL DEFAULT 0,   -- verrou optimiste JPA @Version
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_stock                 CHECK (stock_quantity >= 0 AND reserved_quantity >= 0),
    CONSTRAINT chk_stock_reserved_le     CHECK (reserved_quantity <= stock_quantity),
    CONSTRAINT chk_variant_price         CHECK (price_override_minor IS NULL OR price_override_minor >= 0),
    CONSTRAINT chk_variant_low_threshold CHECK (low_stock_threshold >= 0)
);
CREATE UNIQUE INDEX uq_variant ON product_variant (product_id, color_id, size_id);

CREATE TABLE product_media (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id bigint      NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    color_id   bigint      REFERENCES color (id) ON DELETE SET NULL,
    url        text        NOT NULL,
    type       varchar(10) NOT NULL DEFAULT 'IMAGE',
    view       varchar(12) NOT NULL DEFAULT 'FRONT',
    position   integer     NOT NULL DEFAULT 0,
    alt_text   jsonb,
    width      integer,
    height     integer,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_product_media_type CHECK (type IN ('IMAGE', 'VIDEO')),
    CONSTRAINT chk_product_media_view CHECK (view IN ('FRONT', 'BACK', 'DETAIL', 'LIFESTYLE'))
);
CREATE INDEX idx_product_media_product ON product_media (product_id, position);

-- -------------------------------------------------------------------------------------
-- Custom Studio
-- -------------------------------------------------------------------------------------
CREATE TABLE mockup_template (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    garment_type_id  bigint      NOT NULL REFERENCES garment_type (id) ON DELETE CASCADE,
    mannequin        varchar(10) NOT NULL,
    view             varchar(10) NOT NULL,
    base_layer_url   text        NOT NULL,
    shadow_layer_url text,
    mask_url         text,
    width_px         integer     NOT NULL,
    height_px        integer     NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_mockup_mannequin CHECK (mannequin IN ('MALE', 'FEMALE')),
    CONSTRAINT chk_mockup_view      CHECK (view IN ('FRONT', 'BACK')),
    CONSTRAINT chk_mockup_size      CHECK (width_px > 0 AND height_px > 0),
    CONSTRAINT uq_mockup UNIQUE (garment_type_id, mannequin, view)
);

-- Zone d'impression : coordonnées relatives au mockup (0..1), RG-03
CREATE TABLE print_zone (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    garment_type_id   bigint           NOT NULL REFERENCES garment_type (id) ON DELETE CASCADE,
    code              varchar(40)      NOT NULL,
    name              jsonb            NOT NULL,
    view              varchar(10)      NOT NULL,
    x                 double precision NOT NULL,
    y                 double precision NOT NULL,
    width             double precision NOT NULL,
    height            double precision NOT NULL,
    extra_price_minor bigint           NOT NULL DEFAULT 0,
    currency          char(3)          NOT NULL DEFAULT 'XOF',
    position          integer          NOT NULL DEFAULT 0,
    active            boolean          NOT NULL DEFAULT true,
    created_at        timestamptz      NOT NULL DEFAULT now(),
    updated_at        timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT chk_print_zone_view     CHECK (view IN ('FRONT', 'BACK')),
    CONSTRAINT chk_print_zone_bounds   CHECK (x >= 0 AND y >= 0 AND width > 0 AND height > 0
                                              AND x + width <= 1 AND y + height <= 1),
    CONSTRAINT chk_print_zone_price    CHECK (extra_price_minor >= 0),
    CONSTRAINT chk_print_zone_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT uq_print_zone UNIQUE (garment_type_id, code)
);

CREATE TABLE design (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name              varchar(120) NOT NULL,
    file_url          text         NOT NULL,
    thumbnail_url     text         NOT NULL,
    tags              text[]       NOT NULL DEFAULT '{}',
    premium           boolean      NOT NULL DEFAULT false,
    extra_price_minor bigint       NOT NULL DEFAULT 0,
    currency          char(3)      NOT NULL DEFAULT 'XOF',
    status            varchar(20)  NOT NULL DEFAULT 'DRAFT',
    width_px          integer,
    height_px         integer,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_design_price    CHECK (extra_price_minor >= 0),
    CONSTRAINT chk_design_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT chk_design_status   CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED'))
);
CREATE INDEX idx_design_tags ON design USING GIN (tags);
CREATE INDEX idx_design_status ON design (status);

CREATE TABLE design_zone (
    design_id     bigint NOT NULL REFERENCES design (id) ON DELETE CASCADE,
    print_zone_id bigint NOT NULL REFERENCES print_zone (id) ON DELETE CASCADE,
    PRIMARY KEY (design_id, print_zone_id)
);
CREATE INDEX idx_design_zone_zone ON design_zone (print_zone_id);

CREATE TABLE customization (
    id                   uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    garment_type_id      bigint       NOT NULL REFERENCES garment_type (id) ON DELETE RESTRICT,
    color_id             bigint       NOT NULL REFERENCES color (id) ON DELETE RESTRICT,
    size_id              bigint       REFERENCES size (id) ON DELETE RESTRICT,
    user_id              bigint       REFERENCES app_user (id) ON DELETE SET NULL,
    mannequin            varchar(10)  NOT NULL,
    share_token          varchar(32)  UNIQUE,
    preview_front_url    text,
    preview_back_url     text,
    computed_price_minor bigint       NOT NULL,
    currency             char(3)      NOT NULL DEFAULT 'XOF',
    saved                boolean      NOT NULL DEFAULT false,
    locked               boolean      NOT NULL DEFAULT false,    -- RG-04
    created_at           timestamptz  NOT NULL DEFAULT now(),
    updated_at           timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_customization_mannequin CHECK (mannequin IN ('MALE', 'FEMALE')),
    CONSTRAINT chk_customization_price     CHECK (computed_price_minor >= 0),
    CONSTRAINT chk_customization_currency  CHECK (currency IN ('XOF', 'EUR'))
);
CREATE INDEX idx_customization_user ON customization (user_id) WHERE user_id IS NOT NULL;

-- Placement : offsets relatifs au centre de la zone, échelle relative à la zone (RG-03)
CREATE TABLE design_placement (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customization_id uuid             NOT NULL REFERENCES customization (id) ON DELETE CASCADE,
    design_id        bigint           NOT NULL REFERENCES design (id) ON DELETE RESTRICT,
    print_zone_id    bigint           NOT NULL REFERENCES print_zone (id) ON DELETE RESTRICT,
    scale            double precision NOT NULL DEFAULT 1,
    offset_x         double precision NOT NULL DEFAULT 0,
    offset_y         double precision NOT NULL DEFAULT 0,
    rotation         double precision NOT NULL DEFAULT 0,
    created_at       timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT chk_placement_scale    CHECK (scale > 0 AND scale <= 1),
    CONSTRAINT chk_placement_offset   CHECK (offset_x BETWEEN -0.5 AND 0.5 AND offset_y BETWEEN -0.5 AND 0.5),
    CONSTRAINT chk_placement_rotation CHECK (rotation > -360 AND rotation < 360),
    CONSTRAINT uq_placement_zone UNIQUE (customization_id, print_zone_id)
);

-- -------------------------------------------------------------------------------------
-- Livraison, promotions
-- -------------------------------------------------------------------------------------
CREATE TABLE shipping_zone (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code          varchar(40) NOT NULL UNIQUE,
    name          jsonb       NOT NULL,
    country_codes text[]      NOT NULL DEFAULT '{}',   -- vide = reste du monde
    cities        text[]      NOT NULL DEFAULT '{}',   -- vide = tout le pays
    position      integer     NOT NULL DEFAULT 0,      -- résolution : la plus spécifique d'abord
    active        boolean     NOT NULL DEFAULT true,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE shipping_method (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zone_id          bigint      NOT NULL REFERENCES shipping_zone (id) ON DELETE CASCADE,
    code             varchar(40) NOT NULL,
    name             jsonb       NOT NULL,
    fee_minor        bigint      NOT NULL DEFAULT 0,
    free_above_minor bigint,
    currency         char(3)     NOT NULL DEFAULT 'XOF',
    min_days         integer     NOT NULL DEFAULT 1,
    max_days         integer     NOT NULL DEFAULT 3,
    cash_on_delivery boolean     NOT NULL DEFAULT false,
    position         integer     NOT NULL DEFAULT 0,
    active           boolean     NOT NULL DEFAULT true,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_shipping_fee      CHECK (fee_minor >= 0 AND (free_above_minor IS NULL OR free_above_minor >= 0)),
    CONSTRAINT chk_shipping_days     CHECK (min_days >= 0 AND max_days >= min_days),
    CONSTRAINT chk_shipping_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT uq_shipping_method UNIQUE (zone_id, code)
);

CREATE TABLE promo_code (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                   varchar(40)   NOT NULL UNIQUE,
    type                   varchar(20)   NOT NULL,
    value                  numeric(12,2) NOT NULL,
    currency               char(3),                       -- requis pour FIXED_AMOUNT
    min_order_amount_minor bigint,
    valid_from             timestamptz,
    valid_until            timestamptz,
    max_uses               integer,
    used_count             integer       NOT NULL DEFAULT 0,
    active                 boolean       NOT NULL DEFAULT true,
    created_at             timestamptz   NOT NULL DEFAULT now(),
    updated_at             timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT chk_promo_code_upper CHECK (code = upper(code)),
    CONSTRAINT chk_promo_type       CHECK (type IN ('PERCENTAGE', 'FIXED_AMOUNT')),
    CONSTRAINT chk_promo_value      CHECK (value > 0 AND (type <> 'PERCENTAGE' OR value <= 100)),
    CONSTRAINT chk_promo_currency   CHECK ((type = 'PERCENTAGE') OR currency IN ('XOF', 'EUR')),
    CONSTRAINT chk_promo_period     CHECK (valid_until IS NULL OR valid_from IS NULL OR valid_until > valid_from),
    CONSTRAINT chk_promo_uses       CHECK (used_count >= 0 AND (max_uses IS NULL OR (max_uses > 0 AND used_count <= max_uses))),
    CONSTRAINT chk_promo_min_order  CHECK (min_order_amount_minor IS NULL OR min_order_amount_minor >= 0)
);

-- -------------------------------------------------------------------------------------
-- Panier
-- -------------------------------------------------------------------------------------
CREATE TABLE cart (
    id            uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    session_token varchar(64) NOT NULL UNIQUE,
    user_id       bigint      REFERENCES app_user (id) ON DELETE SET NULL,
    currency      char(3)     NOT NULL DEFAULT 'XOF',
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_cart_currency CHECK (currency IN ('XOF', 'EUR'))
);
CREATE UNIQUE INDEX uq_cart_user ON cart (user_id) WHERE user_id IS NOT NULL;
CREATE INDEX idx_cart_updated ON cart (updated_at);

CREATE TABLE cart_item (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cart_id            uuid        NOT NULL REFERENCES cart (id) ON DELETE CASCADE,
    product_variant_id bigint      REFERENCES product_variant (id) ON DELETE CASCADE,
    customization_id   uuid        REFERENCES customization (id) ON DELETE CASCADE,
    quantity           integer     NOT NULL,
    unit_price_minor   bigint      NOT NULL,
    currency           char(3)     NOT NULL DEFAULT 'XOF',
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_cart_item_source   CHECK ((product_variant_id IS NOT NULL) <> (customization_id IS NOT NULL)),  -- RG-01
    CONSTRAINT chk_cart_item_quantity CHECK (quantity > 0),
    CONSTRAINT chk_cart_item_price    CHECK (unit_price_minor >= 0)
);
CREATE INDEX idx_cart_item_cart ON cart_item (cart_id);

-- -------------------------------------------------------------------------------------
-- Commande, paiement, expédition
-- -------------------------------------------------------------------------------------
CREATE TABLE customer_order (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    number             varchar(20)  NOT NULL UNIQUE,                 -- RG-10 : NC-AAAAMMJJ-XXXX
    user_id            bigint       REFERENCES app_user (id) ON DELETE SET NULL,
    status             varchar(30)  NOT NULL DEFAULT 'EN_ATTENTE_PAIEMENT',
    access_token_hash  char(64)     NOT NULL,                        -- jeton commande (invité), SHA-256
    email              varchar(254) NOT NULL,
    phone              varchar(30)  NOT NULL,
    locale             varchar(5)   NOT NULL DEFAULT 'fr',
    shipping_address   jsonb        NOT NULL,                        -- RG-07 instantané
    shipping_country   char(2)      NOT NULL,
    shipping_method_id bigint       NOT NULL REFERENCES shipping_method (id) ON DELETE RESTRICT,
    promo_code_id      bigint       REFERENCES promo_code (id) ON DELETE RESTRICT,
    subtotal_minor     bigint       NOT NULL,
    shipping_fee_minor bigint       NOT NULL DEFAULT 0,
    discount_minor     bigint       NOT NULL DEFAULT 0,
    total_minor        bigint       NOT NULL,
    currency           char(3)      NOT NULL DEFAULT 'XOF',
    reservation_expires_at timestamptz,                              -- RG-05 : réservation 15 min
    paid_at            timestamptz,
    cancelled_at       timestamptz,
    notes              text,
    version            integer      NOT NULL DEFAULT 0,
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_order_number   CHECK (number ~ '^NC-[0-9]{8}-[A-Z0-9]{4}$'),
    CONSTRAINT chk_order_status   CHECK (status IN ('EN_ATTENTE_PAIEMENT', 'PAYEE', 'CONFIRMEE', 'EN_PRODUCTION',
                                                    'PRETE', 'EXPEDIEE', 'LIVREE', 'ANNULEE', 'REMBOURSEE')),
    CONSTRAINT chk_order_locale   CHECK (locale IN ('fr', 'en')),
    CONSTRAINT chk_order_country  CHECK (shipping_country ~ '^[A-Z]{2}$'),
    CONSTRAINT chk_order_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT chk_order_amounts  CHECK (subtotal_minor >= 0 AND shipping_fee_minor >= 0 AND discount_minor >= 0
                                         AND discount_minor <= subtotal_minor
                                         AND total_minor = subtotal_minor + shipping_fee_minor - discount_minor)
);
CREATE INDEX idx_order_status_created ON customer_order (status, created_at DESC);
CREATE INDEX idx_order_user ON customer_order (user_id) WHERE user_id IS NOT NULL;
CREATE INDEX idx_order_reservation ON customer_order (reservation_expires_at)
    WHERE status = 'EN_ATTENTE_PAIEMENT';

CREATE TABLE order_item (
    id                    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id              bigint       NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    product_variant_id    bigint       REFERENCES product_variant (id) ON DELETE RESTRICT,
    customization_id      uuid         REFERENCES customization (id) ON DELETE RESTRICT,
    product_name_snapshot varchar(255) NOT NULL,                     -- RG-07
    sku                   varchar(64),
    size_label            varchar(10)  NOT NULL,
    color_name            varchar(80)  NOT NULL,
    quantity              integer      NOT NULL,
    unit_price_minor      bigint       NOT NULL,
    currency              char(3)      NOT NULL DEFAULT 'XOF',
    created_at            timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_order_item_source   CHECK ((product_variant_id IS NOT NULL) <> (customization_id IS NOT NULL)),  -- RG-01
    CONSTRAINT chk_order_item_quantity CHECK (quantity > 0),
    CONSTRAINT chk_order_item_price    CHECK (unit_price_minor >= 0)
);
CREATE INDEX idx_order_item_order ON order_item (order_id);
CREATE INDEX idx_order_item_variant ON order_item (product_variant_id) WHERE product_variant_id IS NOT NULL;

CREATE TABLE payment (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id           bigint       NOT NULL REFERENCES customer_order (id) ON DELETE RESTRICT,
    method             varchar(30)  NOT NULL,
    provider           varchar(30)  NOT NULL,
    provider_reference varchar(120) UNIQUE,                          -- clé d'idempotence des webhooks
    amount_minor       bigint       NOT NULL,
    currency           char(3)      NOT NULL DEFAULT 'XOF',
    status             varchar(20)  NOT NULL DEFAULT 'INITIE',
    payment_url        text,
    failure_reason     text,
    raw_payload        jsonb,
    expires_at         timestamptz,
    paid_at            timestamptz,
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_payment_method   CHECK (method IN ('ORANGE_MONEY', 'MOOV_MONEY', 'CARD', 'CASH_ON_DELIVERY')),
    CONSTRAINT chk_payment_status   CHECK (status IN ('INITIE', 'EN_ATTENTE', 'CONFIRME', 'ECHOUE', 'EXPIRE', 'REMBOURSE')),
    CONSTRAINT chk_payment_amount   CHECK (amount_minor > 0),
    CONSTRAINT chk_payment_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT chk_payment_paid_at  CHECK (status NOT IN ('CONFIRME', 'REMBOURSE') OR paid_at IS NOT NULL)
);
CREATE UNIQUE INDEX uq_payment_confirmed ON payment (order_id) WHERE status = 'CONFIRME';   -- RG-06
CREATE INDEX idx_payment_order ON payment (order_id);

CREATE TABLE shipment (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id        bigint       NOT NULL UNIQUE REFERENCES customer_order (id) ON DELETE CASCADE,
    carrier         varchar(80),
    tracking_number varchar(120),
    tracking_url    text,
    status          varchar(20)  NOT NULL DEFAULT 'PENDING',
    shipped_at      timestamptz,
    delivered_at    timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_shipment_status CHECK (status IN ('PENDING', 'SHIPPED', 'IN_TRANSIT', 'DELIVERED', 'RETURNED')),
    CONSTRAINT chk_shipment_dates  CHECK (delivered_at IS NULL OR shipped_at IS NULL OR delivered_at >= shipped_at)
);

-- Journal des mouvements de stock (immuable)
CREATE TABLE stock_movement (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_variant_id bigint      NOT NULL REFERENCES product_variant (id) ON DELETE CASCADE,
    delta              integer     NOT NULL,
    reason             varchar(20) NOT NULL,
    order_id           bigint      REFERENCES customer_order (id) ON DELETE SET NULL,
    created_by         bigint      REFERENCES app_user (id) ON DELETE SET NULL,
    note               text,
    created_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_stock_movement_delta  CHECK (delta <> 0),
    CONSTRAINT chk_stock_movement_reason CHECK (reason IN ('INITIAL', 'RESTOCK', 'ADJUSTMENT', 'SALE', 'RETURN', 'CANCELLATION'))
);
CREATE INDEX idx_stock_movement_variant ON stock_movement (product_variant_id, created_at DESC);

-- -------------------------------------------------------------------------------------
-- Fournisseur
-- -------------------------------------------------------------------------------------
CREATE TABLE supplier (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          varchar(160) NOT NULL,
    contact_email varchar(254),
    contact_phone varchar(30),
    address       text,
    notes         text,
    active        boolean      NOT NULL DEFAULT true,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE supplier_order (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id    bigint      NOT NULL REFERENCES customer_order (id) ON DELETE RESTRICT,
    supplier_id bigint      NOT NULL REFERENCES supplier (id) ON DELETE RESTRICT,
    status      varchar(20) NOT NULL DEFAULT 'BROUILLON',
    sent_at     timestamptz,
    expected_at timestamptz,
    received_at timestamptz,
    notes       text,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_supplier_order_status CHECK (status IN ('BROUILLON', 'ENVOYE', 'ACCEPTE', 'EN_PRODUCTION', 'RECU', 'ANNULE'))
);
CREATE INDEX idx_supplier_order_order ON supplier_order (order_id);
CREATE INDEX idx_supplier_order_status ON supplier_order (status, created_at DESC);

CREATE TABLE supplier_order_item (
    id                bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_order_id bigint  NOT NULL REFERENCES supplier_order (id) ON DELETE CASCADE,
    order_item_id     bigint  NOT NULL REFERENCES order_item (id) ON DELETE RESTRICT,
    quantity          integer NOT NULL,
    CONSTRAINT chk_supplier_order_item_qty CHECK (quantity > 0),
    CONSTRAINT uq_supplier_order_item UNIQUE (supplier_order_id, order_item_id)
);

-- -------------------------------------------------------------------------------------
-- Notifications, communauté, contenus, paramètres
-- -------------------------------------------------------------------------------------
CREATE TABLE notification (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id   bigint       REFERENCES customer_order (id) ON DELETE SET NULL,
    type       varchar(40)  NOT NULL,
    channel    varchar(20)  NOT NULL DEFAULT 'EMAIL',
    recipient  varchar(254) NOT NULL,
    subject    varchar(255),
    status     varchar(20)  NOT NULL DEFAULT 'PENDING',
    attempts   integer      NOT NULL DEFAULT 0,
    last_error text,
    sent_at    timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_notification_type    CHECK (type IN ('ORDER_CREATED', 'PAYMENT_CONFIRMED', 'ORDER_SHIPPED',
                                                        'ADMIN_NEW_ORDER', 'SUPPLIER_ORDER', 'CONTACT_MESSAGE')),
    CONSTRAINT chk_notification_channel CHECK (channel IN ('EMAIL', 'SMS', 'WHATSAPP')),
    CONSTRAINT chk_notification_status  CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT chk_notification_attempts CHECK (attempts >= 0)
);
CREATE INDEX idx_notification_pending ON notification (created_at) WHERE status = 'PENDING';

CREATE TABLE community_join_event (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id   bigint      NOT NULL UNIQUE REFERENCES customer_order (id) ON DELETE CASCADE,
    clicked_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE site_setting (
    key         varchar(100) PRIMARY KEY,
    value       text         NOT NULL,
    description text,
    public      boolean      NOT NULL DEFAULT false,   -- exposable au front sans authentification
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE mindset_block (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type        varchar(20) NOT NULL,
    title       jsonb,
    body        jsonb,
    media_url   text,
    attribution varchar(160),
    position    integer     NOT NULL DEFAULT 0,
    active      boolean     NOT NULL DEFAULT true,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_mindset_block_type CHECK (type IN ('HERO', 'TEXT', 'QUOTE', 'IMAGE', 'VIDEO', 'VALUES'))
);
CREATE INDEX idx_mindset_block_position ON mindset_block (position) WHERE active;

CREATE TABLE testimonial (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    author_name varchar(120) NOT NULL,
    author_city varchar(120),
    quote       jsonb        NOT NULL,
    photo_url   text,
    position    integer      NOT NULL DEFAULT 0,
    approved    boolean      NOT NULL DEFAULT false,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

-- -------------------------------------------------------------------------------------
-- Paramètres par défaut (hypothèses paramétrables — CLAUDE.md). Pas de données de démo ici.
-- -------------------------------------------------------------------------------------
INSERT INTO site_setting (key, value, description, public) VALUES
    ('whatsapp.invite.url',        'https://chat.whatsapp.com/REPLACE_ME', 'Lien d''invitation du groupe NOT CLASSIC MINDSET', false),
    ('checkout.cod.enabled',       'true',          'Paiement à la livraison activé',                             true),
    ('checkout.cod.cities',        'Ouagadougou',   'Villes éligibles au paiement à la livraison (séparées par des virgules)', true),
    ('currency.default',           'XOF',           'Devise par défaut (Burkina Faso)',                           true),
    ('currency.international',     'EUR',           'Devise des commandes internationales',                       true),
    ('currency.rate.XOF_EUR',      '655.957',       'Taux fixe : nombre de XOF pour 1 EUR',                       true),
    ('order.reservation.minutes',  '15',            'Durée de réservation du stock à la création de commande',    false),
    ('supplier.notification.mode', 'EMAIL',         'Mode de transmission des ordres fournisseur (EMAIL)',        false),
    ('production.mode',            'PRINT_ON_DEMAND', 'Mode de production (impression à la demande)',             false),
    ('admin.notification.email',   'admin@notclassic.local', 'Destinataire des alertes nouvelle commande',        false);
