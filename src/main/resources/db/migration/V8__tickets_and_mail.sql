-- =====================================================================================
-- NOT CLASSIC — V8 : billets nominatifs à QR code, commandes de billets séparées, e-mails
-- =====================================================================================

-- Deux parcours : articles (livrés) et billets (dématérialisés, sans livraison ni paiement à la livraison)
ALTER TABLE customer_order ADD COLUMN kind varchar(20) NOT NULL DEFAULT 'MERCHANDISE';
ALTER TABLE customer_order ADD CONSTRAINT chk_order_kind CHECK (kind IN ('MERCHANDISE', 'TICKETS'));
ALTER TABLE customer_order ALTER COLUMN shipping_method_id DROP NOT NULL;
ALTER TABLE customer_order ADD CONSTRAINT chk_order_shipping CHECK (kind = 'TICKETS' OR shipping_method_id IS NOT NULL);

-- Un billet par place achetée. Le QR code contient l'identifiant signé HMAC (jamais stocké : recalculé)
CREATE TABLE ticket (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                varchar(20)  NOT NULL UNIQUE,                  -- NCT-XXXX-XXXX, saisi au contrôle
    order_id            bigint       NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    order_item_id       bigint       NOT NULL REFERENCES order_item (id) ON DELETE CASCADE,
    event_id            bigint       NOT NULL REFERENCES event (id) ON DELETE RESTRICT,
    ticket_tier_id      bigint       NOT NULL REFERENCES event_ticket_tier (id) ON DELETE RESTRICT,
    user_id             bigint       REFERENCES app_user (id) ON DELETE SET NULL,
    holder_name         varchar(200) NOT NULL,
    holder_email        varchar(254) NOT NULL,
    included_variant_id bigint       REFERENCES product_variant (id) ON DELETE SET NULL,
    included_item       varchar(255),                                  -- instantané « Essential Tee — Noir · L »
    status              varchar(20)  NOT NULL DEFAULT 'VALID',
    checked_in_at       timestamptz,
    checked_in_by       bigint       REFERENCES app_user (id) ON DELETE SET NULL,
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_ticket_code   CHECK (code ~ '^NCT-[A-Z0-9]{4}-[A-Z0-9]{4}$'),
    CONSTRAINT chk_ticket_status CHECK (status IN ('VALID', 'USED', 'CANCELLED')),
    CONSTRAINT chk_ticket_used   CHECK (status <> 'USED' OR checked_in_at IS NOT NULL)
);
CREATE INDEX idx_ticket_order ON ticket (order_id);
CREATE INDEX idx_ticket_user ON ticket (user_id) WHERE user_id IS NOT NULL;
CREATE INDEX idx_ticket_event ON ticket (event_id, status);

-- E-mails : billets émis, et clé de réessai (un même e-mail n'est envoyé qu'une fois par commande)
ALTER TABLE notification DROP CONSTRAINT chk_notification_type;
ALTER TABLE notification ADD CONSTRAINT chk_notification_type CHECK (type IN ('ORDER_CREATED', 'PAYMENT_CONFIRMED',
    'ORDER_SHIPPED', 'ADMIN_NEW_ORDER', 'SUPPLIER_ORDER', 'CONTACT_MESSAGE', 'TICKETS_ISSUED'));
CREATE UNIQUE INDEX uq_notification_order_type ON notification (order_id, type) WHERE order_id IS NOT NULL;
