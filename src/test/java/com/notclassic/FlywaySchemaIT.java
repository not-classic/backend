package com.notclassic;

import com.notclassic.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Vérifie que les migrations créent les 38 tables du modèle physique + media_file (V4) et que les contraintes clés (RG-01, RG-06, stock) tiennent. */
@Transactional
class FlywaySchemaIT extends AbstractIntegrationTest {

    private static final List<String> EXPECTED_TABLES = List.of(
            "category", "collection", "collection_product", "color", "size", "size_guide", "garment_type",
            "garment_type_color", "product", "product_variant", "product_media", "stock_movement",
            "mockup_template", "print_zone", "design", "design_zone", "customization", "design_placement",
            "app_user", "refresh_token", "address", "cart", "cart_item", "customer_order", "order_item",
            "payment", "shipping_zone", "shipping_method", "shipment", "promo_code", "supplier",
            "supplier_order", "supplier_order_item", "notification", "site_setting", "community_join_event",
            "mindset_block", "testimonial",
            // V4 : médias stockés dans PostgreSQL
            "media_file",
            // V5 : identités Google / Apple, modèles 3D du Studio
            "user_identity", "garment_model",
            // V6 : OUR EVENTS
            "event", "event_ticket_tier",
            // V8 : billets nominatifs à QR code
            "ticket");

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void createsAllTablesOfThePhysicalModel() {
        List<String> tables = jdbc.queryForList("""
                select table_name from information_schema.tables
                where table_schema = 'public' and table_type = 'BASE TABLE'
                  and table_name <> 'flyway_schema_history'
                """, String.class);
        assertThat(tables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);
    }

    @Test
    void seedsConfigurableSettings() {
        assertThat(jdbc.queryForObject("select value from site_setting where key = 'checkout.cod.enabled'", String.class))
                .isEqualTo("true");
        assertThat(jdbc.queryForObject("select count(*) from site_setting where key = 'whatsapp.invite.url'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void cartItemMustReferenceVariantXorCustomization() {
        jdbc.update("insert into cart (session_token) values ('tok-xor')");
        assertThatThrownBy(() -> jdbc.update("""
                insert into cart_item (cart_id, quantity, unit_price_minor)
                select id, 1, 1000 from cart where session_token = 'tok-xor'
                """))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_cart_item_source");
    }

    @Test
    void onlyOneConfirmedPaymentPerOrder() {
        Long orderId = insertOrder();
        String insertPayment = """
                insert into payment (order_id, method, provider, amount_minor, status, paid_at)
                values (?, 'ORANGE_MONEY', 'FAKE', 15000, 'CONFIRME', now())
                """;
        jdbc.update(insertPayment, orderId);
        assertThatThrownBy(() -> jdbc.update(insertPayment, orderId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_payment_confirmed");
    }

    @Test
    void orderTotalsMustBeConsistent() {
        assertThatThrownBy(() -> insertOrder(15000, 2000, 0, 99999))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_order_amounts");
    }

    @Test
    void stockCannotBeNegative() {
        Long variantId = insertVariant();
        assertThatThrownBy(() -> jdbc.update("update product_variant set stock_quantity = -1 where id = ?", variantId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_stock");
    }

    private Long insertOrder() {
        return insertOrder(15000, 2000, 0, 17000);
    }

    private Long insertOrder(long subtotal, long shipping, long discount, long total) {
        Long zoneId = jdbc.queryForObject("""
                insert into shipping_zone (code, name, country_codes) values ('BF-' || left(gen_random_uuid()::text, 8), '{"fr":"Ouaga"}', '{BF}')
                returning id""", Long.class);
        Long methodId = jdbc.queryForObject("""
                insert into shipping_method (zone_id, code, name, fee_minor) values (?, 'COURIER', '{"fr":"Coursier"}', 2000)
                returning id""", Long.class, zoneId);
        return jdbc.queryForObject("""
                insert into customer_order (number, access_token_hash, email, phone, shipping_address, shipping_country,
                    shipping_method_id, subtotal_minor, shipping_fee_minor, discount_minor, total_minor)
                values ('NC-' || to_char(now(), 'YYYYMMDD') || '-' || upper(substr(md5(random()::text), 1, 4)),
                        repeat('a', 64), 'client@test.bf', '+22670000000', '{"city":"Ouagadougou"}', 'BF', ?, ?, ?, ?, ?)
                returning id""", Long.class, methodId, subtotal, shipping, discount, total);
    }

    private Long insertVariant() {
        Long categoryId = jdbc.queryForObject(
                "insert into category (slug, name) values ('t-shirts', '{\"fr\":\"T-shirts\"}') returning id", Long.class);
        Long typeId = jdbc.queryForObject(
                "insert into garment_type (code, name) values ('TSHIRT', '{\"fr\":\"T-shirt\"}') returning id", Long.class);
        Long colorId = jdbc.queryForObject(
                "insert into color (code, name, hex_code) values ('BLACK', '{\"fr\":\"Noir\"}', '#111111') returning id", Long.class);
        Long sizeId = jdbc.queryForObject("insert into size (label) values ('M') returning id", Long.class);
        Long productId = jdbc.queryForObject("""
                insert into product (slug, name, base_price_minor, category_id, garment_type_id)
                values ('mindset-tee', '{"fr":"Mindset Tee"}', 15000, ?, ?) returning id""", Long.class, categoryId, typeId);
        return jdbc.queryForObject("""
                insert into product_variant (sku, product_id, color_id, size_id, stock_quantity)
                values ('NC-MT-BLK-M', ?, ?, ?, 5) returning id""", Long.class, productId, colorId, sizeId);
    }
}
