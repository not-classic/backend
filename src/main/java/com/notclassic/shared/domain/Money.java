package com.notclassic.shared.domain;

import java.util.Objects;

/**
 * Montant en unités mineures + devise (décision d'architecture n° 3).
 * XOF n'a pas de sous-unité : 15000 = 15 000 F CFA. EUR : 2500 = 25,00 €.
 * Immuable ; toute opération entre devises différentes est refusée.
 */
public record Money(long amount, CurrencyCode currency) implements Comparable<Money> {

    public Money {
        Objects.requireNonNull(currency, "currency");
    }

    public static Money of(long amount, CurrencyCode currency) {
        return new Money(amount, currency);
    }

    public static Money zero(CurrencyCode currency) {
        return new Money(0, currency);
    }

    public static Money xof(long amount) {
        return new Money(amount, CurrencyCode.XOF);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(amount, other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(amount, other.amount), currency);
    }

    public Money times(int quantity) {
        return new Money(Math.multiplyExact(amount, quantity), currency);
    }

    /** Pourcentage arrondi au plus proche (demi vers le haut), en unités mineures. */
    public Money percentage(double percent) {
        if (percent < 0 || percent > 100) {
            throw new IllegalArgumentException("percent must be within [0, 100]");
        }
        return new Money(Math.round(amount * percent / 100.0), currency);
    }

    public Money min(Money other) {
        requireSameCurrency(other);
        return amount <= other.amount ? this : other;
    }

    public boolean isNegative() {
        return amount < 0;
    }

    public boolean isGreaterThanOrEqual(Money other) {
        return compareTo(other) >= 0;
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(amount, other.amount);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (currency != other.currency) {
            throw new CurrencyMismatchException(currency, other.currency);
        }
    }

    public static class CurrencyMismatchException extends IllegalArgumentException {
        public CurrencyMismatchException(CurrencyCode a, CurrencyCode b) {
            super("Currency mismatch: " + a + " vs " + b);
        }
    }
}
