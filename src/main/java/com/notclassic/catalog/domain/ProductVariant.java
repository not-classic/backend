package com.notclassic.catalog.domain;

import com.notclassic.shared.domain.BaseEntity;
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
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Déclinaison couleur × taille. Stock libre = stock − réservé (RG-05).
 * Verrou optimiste {@code @Version} : deux réservations concurrentes ne peuvent pas survendre.
 */
@Getter
@Setter
@Entity
@Table(name = "product_variant")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductVariant extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 64)
    private String sku;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "color_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private Color color;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "size_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private Size size;

    @Column(name = "price_override_minor")
    private Long priceOverrideMinor;

    @Column(name = "stock_quantity", nullable = false)
    @Setter(AccessLevel.NONE)
    private int stockQuantity;

    @Column(name = "reserved_quantity", nullable = false)
    @Setter(AccessLevel.NONE)
    private int reservedQuantity;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold = 3;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    @Column(nullable = false)
    @Setter(AccessLevel.NONE)
    private int version;

    ProductVariant(Product product, Color color, Size size, String sku) {
        this.product = product;
        this.color = color;
        this.size = size;
        this.sku = sku;
    }

    public Money effectivePrice() {
        Money base = product.basePrice();
        return priceOverrideMinor == null ? base : Money.of(priceOverrideMinor, base.currency());
    }

    public int availableQuantity() {
        return Math.max(0, stockQuantity - reservedQuantity);
    }

    public boolean isAvailable() {
        return active && availableQuantity() > 0;
    }

    public StockLevel stockLevel() {
        int available = active ? availableQuantity() : 0;
        if (available == 0) {
            return StockLevel.SOLD_OUT;
        }
        return available <= lowStockThreshold ? StockLevel.LOW_STOCK : StockLevel.IN_STOCK;
    }

    /**
     * Fixe le stock physique (saisie admin) et retourne l'écart à journaliser.
     * Le stock ne peut pas descendre sous la quantité réservée par des commandes en attente.
     */
    public int adjustStockTo(int newQuantity) {
        if (newQuantity < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        if (newQuantity < reservedQuantity) {
            throw new IllegalStateException("Stock cannot be lower than the reserved quantity (" + reservedQuantity + ")");
        }
        int delta = newQuantity - stockQuantity;
        stockQuantity = newQuantity;
        return delta;
    }

    /** Réserve du stock à la création de commande (RG-05). */
    public void reserve(int quantity) {
        requirePositive(quantity);
        if (!active || quantity > availableQuantity()) {
            throw new IllegalStateException("Insufficient stock for " + sku);
        }
        reservedQuantity += quantity;
    }

    /** Libère une réservation (expiration ou annulation). */
    public void release(int quantity) {
        requirePositive(quantity);
        reservedQuantity = Math.max(0, reservedQuantity - quantity);
    }

    /** Paiement confirmé : la réservation devient une sortie de stock définitive. */
    public void commitReservation(int quantity) {
        requirePositive(quantity);
        if (quantity > reservedQuantity) {
            throw new IllegalStateException("Cannot commit more than the reserved quantity for " + sku);
        }
        reservedQuantity -= quantity;
        stockQuantity -= quantity;
    }

    private static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
    }
}
