package com.notclassic.events.domain;

import com.notclassic.shared.domain.BaseEntity;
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
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

/**
 * Catégorie de billets (ex. « Accès », « Accès + T-shirt », « VIP »). Peut inclure un article NOT CLASSIC
 * (référencé par l'identifiant du produit : le catalogue reste propriétaire de ses entités).
 * Places restantes = quantité − vendues − réservées ; verrou optimiste pour la vente (Sprint 3).
 */
@Getter
@Setter
@Entity
@Table(name = "event_ticket_tier")
@NoArgsConstructor
public class TicketTier extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private Event event;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> description;

    @Column(name = "price_minor", nullable = false)
    private long priceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency = CurrencyCode.XOF.name();

    @Column(nullable = false)
    @Setter(AccessLevel.NONE)
    private int quantity;

    @Column(name = "sold_quantity", nullable = false)
    @Setter(AccessLevel.NONE)
    private int soldQuantity;

    @Column(name = "reserved_quantity", nullable = false)
    @Setter(AccessLevel.NONE)
    private int reservedQuantity;

    @Column(name = "max_per_order", nullable = false)
    private int maxPerOrder = 10;

    @Column(name = "sales_start")
    private Instant salesStart;

    @Column(name = "sales_end")
    private Instant salesEnd;

    @Column(name = "included_product_id")
    private Long includedProductId;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    @Column(nullable = false)
    @Setter(AccessLevel.NONE)
    private int version;

    void attachTo(Event event) {
        this.event = event;
    }

    public Money price() {
        return Money.of(priceMinor, CurrencyCode.valueOf(currency));
    }

    public int remaining() {
        return Math.max(0, quantity - soldQuantity - reservedQuantity);
    }

    public boolean isSoldOut() {
        return remaining() == 0;
    }

    /** En vente : catégorie active, événement publié et à venir, fenêtre de vente ouverte, places restantes. */
    public boolean isOnSale(Instant now) {
        return active && event.isPublished() && event.getStartsAt().isAfter(now)
                && (salesStart == null || !salesStart.isAfter(now))
                && (salesEnd == null || salesEnd.isAfter(now))
                && remaining() > 0;
    }

    /** Fixe la jauge ; jamais sous les billets déjà vendus ou réservés. */
    public void changeQuantity(int newQuantity) {
        if (newQuantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (newQuantity < soldQuantity + reservedQuantity) {
            throw new IllegalStateException("Quantity cannot be lower than tickets already sold or reserved ("
                    + (soldQuantity + reservedQuantity) + ")");
        }
        this.quantity = newQuantity;
    }

    /** Réservation à la commande puis confirmation au paiement (utilisés par le Sprint 3). */
    public void reserve(int count) {
        if (count <= 0 || count > remaining() || count > maxPerOrder) {
            throw new IllegalStateException("Not enough tickets left");
        }
        reservedQuantity += count;
    }

    public void confirm(int count) {
        if (count <= 0 || count > reservedQuantity) {
            throw new IllegalStateException("Cannot confirm more tickets than reserved");
        }
        reservedQuantity -= count;
        soldQuantity += count;
    }

    public void release(int count) {
        reservedQuantity = Math.max(0, reservedQuantity - Math.max(0, count));
    }

    /** Remboursement : les billets vendus redeviennent disponibles. */
    public void refund(int count) {
        soldQuantity = Math.max(0, soldQuantity - Math.max(0, count));
    }
}
