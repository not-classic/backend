package com.notclassic.ordering.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Commande (table customer_order). Le cycle de vie passe exclusivement par {@link #transitionTo} (décision n° 8).
 * Montants figés à la création : total = sous-total + livraison − remise (contrainte CHECK).
 */
@Getter
@Entity
@Table(name = "customer_order")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends BaseEntity {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // sans 0/O ni 1/I : lisible au téléphone
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneId.of("Africa/Ouagadougou"));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String number;

    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status = OrderStatus.EN_ATTENTE_PAIEMENT;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "access_token_hash", nullable = false, length = 64)
    private String accessTokenHash;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(nullable = false, length = 5)
    private String locale = "fr";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "shipping_address", nullable = false)
    private Map<String, String> shippingAddress;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shipping_country", nullable = false, length = 2)
    private String shippingCountry;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderKind kind = OrderKind.MERCHANDISE;

    /** Null pour une commande de billets (rien à livrer). */
    @Column(name = "shipping_method_id")
    private Long shippingMethodId;

    @Column(name = "promo_code_id")
    private Long promoCodeId;

    @Column(name = "subtotal_minor", nullable = false)
    private long subtotalMinor;

    @Column(name = "shipping_fee_minor", nullable = false)
    private long shippingFeeMinor;

    @Column(name = "discount_minor", nullable = false)
    private long discountMinor;

    @Column(name = "total_minor", nullable = false)
    private long totalMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "reservation_expires_at")
    private Instant reservationExpiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Setter
    private String notes;

    @Version
    @Column(nullable = false)
    private int version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    /** Paramètres de création : montants déjà calculés par le service (prix recalculés serveur). */
    public record Draft(OrderKind kind, Long userId, String email, String phone, String locale,
                        Map<String, String> shippingAddress, String shippingCountry, Long shippingMethodId,
                        Long promoCodeId, Money shippingFee, Money discount, Instant reservationExpiresAt) {
    }

    public static Order create(Draft d, List<OrderItem> items, String accessTokenHash, Instant now) {
        if (items.isEmpty()) {
            throw new IllegalArgumentException("An order needs at least one item");
        }
        boolean tickets = items.stream().allMatch(i -> i.kind() == OrderItem.Kind.TICKET);
        if (d.kind() == OrderKind.TICKETS ? !tickets : items.stream().anyMatch(i -> i.kind() == OrderItem.Kind.TICKET)) {
            throw new IllegalArgumentException("Tickets and items are ordered separately");
        }
        Order o = new Order();
        o.kind = d.kind();
        o.number = newNumber(now);
        o.userId = d.userId();
        o.email = d.email();
        o.phone = d.phone();
        o.locale = d.locale();
        o.shippingAddress = d.shippingAddress();
        o.shippingCountry = d.shippingCountry();
        o.shippingMethodId = d.shippingMethodId();
        o.promoCodeId = d.promoCodeId();
        o.accessTokenHash = accessTokenHash;
        o.reservationExpiresAt = d.reservationExpiresAt();
        items.forEach(o::addItem);
        Money subtotal = items.stream().map(OrderItem::lineTotal).reduce(Money::plus).orElseThrow();
        Money discount = d.discount() == null ? Money.zero(subtotal.currency()) : d.discount().min(subtotal);
        Money total = subtotal.plus(d.shippingFee()).minus(discount);
        o.currency = subtotal.currency().name();
        o.subtotalMinor = subtotal.amount();
        o.shippingFeeMinor = d.shippingFee().amount();
        o.discountMinor = discount.amount();
        o.totalMinor = total.amount();
        return o;
    }

    /** RG-10 : NC-AAAAMMJJ-XXXX (date de Ouagadougou, 4 caractères aléatoires). */
    public static String newNumber(Instant now) {
        StringBuilder suffix = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            suffix.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return "NC-" + DAY.format(now) + "-" + suffix;
    }

    /** En cas de collision du numéro aléatoire (rarissime), on en tire un autre avant l'insertion. */
    public void renumber(Instant now) {
        this.number = newNumber(now);
    }

    private void addItem(OrderItem item) {
        item.attachTo(this);
        items.add(item);
    }

    /** Machine à états (décision n° 8) : toute transition non prévue lève {@link InvalidOrderTransitionException}. */
    public void transitionTo(OrderStatus target, Instant now) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidOrderTransitionException(status, target);
        }
        switch (target) {
            case PAYEE -> {
                paidAt = now;
                reservationExpiresAt = null;
            }
            case CONFIRMEE -> reservationExpiresAt = null;
            case ANNULEE -> {
                cancelledAt = now;
                reservationExpiresAt = null;
            }
            default -> {
            }
        }
        status = target;
    }

    /** Encaissement constaté après une étape de livraison (ex. payé au coursier) : la date est notée, l'état reste. */
    public void recordPayment(Instant at) {
        if (paidAt == null) {
            paidAt = at;
        }
    }

    public boolean isReservationExpired(Instant now) {
        return status == OrderStatus.EN_ATTENTE_PAIEMENT && reservationExpiresAt != null && !reservationExpiresAt.isAfter(now);
    }

    public CurrencyCode currencyCode() {
        return CurrencyCode.valueOf(currency);
    }

    public Money subtotal() {
        return Money.of(subtotalMinor, currencyCode());
    }

    public Money shippingFee() {
        return Money.of(shippingFeeMinor, currencyCode());
    }

    public Money discount() {
        return Money.of(discountMinor, currencyCode());
    }

    public Money total() {
        return Money.of(totalMinor, currencyCode());
    }

    public boolean isTicketOrder() {
        return kind == OrderKind.TICKETS;
    }

    public String shippingCity() {
        return shippingAddress == null ? null : shippingAddress.get("city");
    }
}
