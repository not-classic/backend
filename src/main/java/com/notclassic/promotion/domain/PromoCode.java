package com.notclassic.promotion.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

/** Code promo (RG-09) : pourcentage ou montant fixe, période, plafond d'utilisations, minimum de commande. */
@Getter
@Setter
@Entity
@Table(name = "promo_code")
@NoArgsConstructor
public class PromoCode extends BaseEntity {

    public enum Type { PERCENTAGE, FIXED_AMOUNT }

    /** Raison d'un refus, exposée au client sous forme de code stable. */
    public enum Rejection { INACTIVE, NOT_STARTED, EXPIRED, EXHAUSTED, MIN_ORDER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    /** Pourcentage (0–100) ou montant fixe en unités principales de {@link #currency}. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal value;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 3)
    private String currency;

    @Column(name = "min_order_amount_minor")
    private Long minOrderAmountMinor;

    @Column(name = "valid_from")
    private Instant validFrom;

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "max_uses")
    private Integer maxUses;

    @Column(name = "used_count", nullable = false)
    @Setter(AccessLevel.NONE)
    private int usedCount;

    @Column(nullable = false)
    private boolean active = true;

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(java.util.Locale.ROOT);
    }

    /** Montant minimum exprimé dans la devise du code (XOF par défaut pour un pourcentage). */
    private Money minOrder() {
        if (minOrderAmountMinor == null) {
            return null;
        }
        return Money.of(minOrderAmountMinor, currency == null ? CurrencyCode.XOF : CurrencyCode.valueOf(currency));
    }

    public Rejection check(Money subtotal, Instant now, CurrencyConverter converter) {
        if (!active) {
            return Rejection.INACTIVE;
        }
        if (validFrom != null && now.isBefore(validFrom)) {
            return Rejection.NOT_STARTED;
        }
        if (validUntil != null && !now.isBefore(validUntil)) {
            return Rejection.EXPIRED;
        }
        if (maxUses != null && usedCount >= maxUses) {
            return Rejection.EXHAUSTED;
        }
        Money min = converter.convert(minOrder(), subtotal.currency());
        if (min != null && subtotal.compareTo(min) < 0) {
            return Rejection.MIN_ORDER;
        }
        return null;
    }

    /** Remise sur le sous-total (jamais au-delà du sous-total), dans la devise de la commande. */
    public Money discountOn(Money subtotal, CurrencyConverter converter) {
        Money discount;
        if (type == Type.PERCENTAGE) {
            discount = subtotal.percentage(value.doubleValue());
        } else {
            CurrencyCode codeCurrency = CurrencyCode.valueOf(currency);
            long minor = value.movePointRight(codeCurrency.fractionDigits()).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
            discount = converter.convert(Money.of(minor, codeCurrency), subtotal.currency());
        }
        return discount.min(subtotal);
    }

    /** Paiement confirmé (RG-09). Au-delà du plafond, la contrainte CHECK refusera la mise à jour. */
    public void recordUse() {
        usedCount++;
    }
}
