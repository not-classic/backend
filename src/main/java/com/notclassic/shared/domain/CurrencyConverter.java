package com.notclassic.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Conversion à taux fixe XOF ↔ EUR (site_setting currency.rate.XOF_EUR : nombre de XOF pour 1 EUR).
 * Le franc CFA est arrimé à l'euro (655,957) : la conversion est exacte au centime près, arrondie demi vers le haut.
 */
public record CurrencyConverter(BigDecimal xofPerEur) {

    public static final BigDecimal OFFICIAL_RATE = new BigDecimal("655.957");

    public CurrencyConverter {
        Objects.requireNonNull(xofPerEur, "xofPerEur");
        if (xofPerEur.signum() <= 0) {
            throw new IllegalArgumentException("Rate must be positive");
        }
    }

    public Money convert(Money money, CurrencyCode target) {
        if (money == null || money.currency() == target) {
            return money;
        }
        BigDecimal amount = BigDecimal.valueOf(money.amount());
        BigDecimal converted = money.currency() == CurrencyCode.XOF
                // XOF (sans sous-unité) → centimes d'euro
                ? amount.multiply(BigDecimal.valueOf(100)).divide(xofPerEur, 0, RoundingMode.HALF_UP)
                // centimes d'euro → XOF
                : amount.multiply(xofPerEur).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
        return Money.of(converted.longValueExact(), target);
    }
}
