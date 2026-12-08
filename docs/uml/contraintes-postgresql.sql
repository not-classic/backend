-- NOT CLASSIC — Contraintes et index clés (à intégrer dans les migrations Flyway)

-- Une ligne = un produit standard XOR une personnalisation
ALTER TABLE order_item ADD CONSTRAINT chk_order_item_source
  CHECK ((product_variant_id IS NOT NULL) <> (customization_id IS NOT NULL));
ALTER TABLE cart_item ADD CONSTRAINT chk_cart_item_source
  CHECK ((product_variant_id IS NOT NULL) <> (customization_id IS NOT NULL));

-- Stock jamais négatif ; verrou optimiste via la colonne version (JPA @Version)
ALTER TABLE product_variant ADD CONSTRAINT chk_stock
  CHECK (stock_quantity >= 0 AND reserved_quantity >= 0);
CREATE UNIQUE INDEX uq_variant ON product_variant(product_id, color_id, size_id);

-- Un seul paiement confirmé par commande
CREATE UNIQUE INDEX uq_payment_confirmed ON payment(order_id) WHERE status = 'CONFIRME';

-- Lectures fréquentes
CREATE INDEX idx_product_status_category ON product(status, category_id);
CREATE INDEX idx_order_status_created ON customer_order(status, created_at DESC);
CREATE INDEX idx_design_tags ON design USING GIN (tags);
