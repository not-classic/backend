package com.notclassic.ordering.domain;

import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Ligne de commande : produit standard (variante), création Studio, ou billet (avec éventuellement la variante
 * de l'article inclus). Instantanés de nom, taille, couleur, prix et visuel (RG-07).
 */
@Getter
@Entity
@Table(name = "order_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

    public enum Kind { PRODUCT, CUSTOMIZATION, TICKET }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "product_variant_id")
    private Long productVariantId;

    @Column(name = "customization_id")
    private UUID customizationId;

    @Column(name = "ticket_tier_id")
    private Long ticketTierId;

    @Column(name = "product_name_snapshot", nullable = false)
    private String productName;

    @Column(length = 64)
    private String sku;

    @Column(name = "size_label", nullable = false, length = 10)
    private String sizeLabel;

    @Column(name = "color_name", nullable = false, length = 80)
    private String colorName;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price_minor", nullable = false)
    private long unitPriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "image_url")
    private String imageUrl;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private OrderItem(Long variantId, UUID customizationId, Long tierId, String name, String sku, String size,
                      String color, int quantity, Money unitPrice, String imageUrl) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        this.productVariantId = variantId;
        this.customizationId = customizationId;
        this.ticketTierId = tierId;
        this.productName = truncate(name, 255);
        this.sku = sku;
        this.sizeLabel = truncate(size == null || size.isBlank() ? "-" : size, 10);
        this.colorName = truncate(color == null || color.isBlank() ? "-" : color, 80);
        this.quantity = quantity;
        this.unitPriceMinor = unitPrice.amount();
        this.currency = unitPrice.currency().name();
        this.imageUrl = imageUrl;
    }

    public static OrderItem product(Long variantId, String name, String sku, String size, String color, int quantity,
                                    Money unitPrice, String imageUrl) {
        return new OrderItem(variantId, null, null, name, sku, size, color, quantity, unitPrice, imageUrl);
    }

    public static OrderItem customization(UUID customizationId, String name, String size, String color, int quantity,
                                          Money unitPrice, String imageUrl) {
        return new OrderItem(null, customizationId, null, name, null, size, color, quantity, unitPrice, imageUrl);
    }

    /** includedVariantId : variante (taille) de l'article NOT CLASSIC inclus, ou null pour une entrée seule. */
    public static OrderItem ticket(Long tierId, Long includedVariantId, String name, String sku, String size, String color,
                                   int quantity, Money unitPrice, String imageUrl) {
        return new OrderItem(includedVariantId, null, tierId, name, sku, size, color, quantity, unitPrice, imageUrl);
    }

    void attachTo(Order order) {
        this.order = order;
    }

    public Kind kind() {
        return ticketTierId != null ? Kind.TICKET : customizationId != null ? Kind.CUSTOMIZATION : Kind.PRODUCT;
    }

    public Money unitPrice() {
        return Money.of(unitPriceMinor, CurrencyCode.valueOf(currency));
    }

    public Money lineTotal() {
        return unitPrice().times(quantity);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
