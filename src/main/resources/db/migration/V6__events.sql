-- =====================================================================================
-- NOT CLASSIC — V6 : OUR EVENTS (événements NOT CLASSIC et billetterie)
-- Un billet appartient à une catégorie (« tier ») et peut inclure un article NOT CLASSIC (taille choisie à l'achat).
-- =====================================================================================

CREATE TABLE event (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug            varchar(120) NOT NULL UNIQUE,
    title           jsonb        NOT NULL,
    subtitle        jsonb,
    description     jsonb,
    venue_name      varchar(160) NOT NULL,
    address         varchar(255),
    city            varchar(120) NOT NULL,
    country_code    char(2)      NOT NULL DEFAULT 'BF',
    starts_at       timestamptz  NOT NULL,
    ends_at         timestamptz,
    cover_image_url text,
    status          varchar(20)  NOT NULL DEFAULT 'DRAFT',
    featured        boolean      NOT NULL DEFAULT false,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_event_slug    CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT chk_event_status  CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    CONSTRAINT chk_event_country CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT chk_event_dates   CHECK (ends_at IS NULL OR ends_at > starts_at)
);
CREATE INDEX idx_event_status_start ON event (status, starts_at);

CREATE TABLE event_ticket_tier (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id            bigint      NOT NULL REFERENCES event (id) ON DELETE CASCADE,
    name                jsonb       NOT NULL,
    description         jsonb,
    price_minor         bigint      NOT NULL,
    currency            char(3)     NOT NULL DEFAULT 'XOF',
    quantity            integer     NOT NULL,
    sold_quantity       integer     NOT NULL DEFAULT 0,
    reserved_quantity   integer     NOT NULL DEFAULT 0,
    max_per_order       integer     NOT NULL DEFAULT 10,
    sales_start         timestamptz,
    sales_end           timestamptz,
    included_product_id bigint      REFERENCES product (id) ON DELETE RESTRICT,
    position            integer     NOT NULL DEFAULT 0,
    active              boolean     NOT NULL DEFAULT true,
    version             integer     NOT NULL DEFAULT 0,
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_tier_price    CHECK (price_minor >= 0),
    CONSTRAINT chk_tier_currency CHECK (currency IN ('XOF', 'EUR')),
    CONSTRAINT chk_tier_quantity CHECK (quantity > 0 AND sold_quantity >= 0 AND reserved_quantity >= 0
                                        AND sold_quantity + reserved_quantity <= quantity),
    CONSTRAINT chk_tier_max      CHECK (max_per_order BETWEEN 1 AND 50),
    CONSTRAINT chk_tier_sales    CHECK (sales_end IS NULL OR sales_start IS NULL OR sales_end > sales_start)
);
CREATE INDEX idx_tier_event ON event_ticket_tier (event_id, position);

-- RG-01 étendue : une ligne = un produit standard, OU une création, OU un billet
-- (le billet porte éventuellement la variante — taille / couleur — de l'article inclus).
ALTER TABLE cart_item ADD COLUMN ticket_tier_id bigint REFERENCES event_ticket_tier (id) ON DELETE CASCADE;
ALTER TABLE cart_item DROP CONSTRAINT chk_cart_item_source;
ALTER TABLE cart_item ADD CONSTRAINT chk_cart_item_source CHECK (
       (customization_id IS NOT NULL AND product_variant_id IS NULL AND ticket_tier_id IS NULL)
    OR (customization_id IS NULL AND ticket_tier_id IS NULL AND product_variant_id IS NOT NULL)
    OR (customization_id IS NULL AND ticket_tier_id IS NOT NULL));

ALTER TABLE order_item ADD COLUMN ticket_tier_id bigint REFERENCES event_ticket_tier (id) ON DELETE RESTRICT;
ALTER TABLE order_item DROP CONSTRAINT chk_order_item_source;
ALTER TABLE order_item ADD CONSTRAINT chk_order_item_source CHECK (
       (customization_id IS NOT NULL AND product_variant_id IS NULL AND ticket_tier_id IS NULL)
    OR (customization_id IS NULL AND ticket_tier_id IS NULL AND product_variant_id IS NOT NULL)
    OR (customization_id IS NULL AND ticket_tier_id IS NOT NULL));
