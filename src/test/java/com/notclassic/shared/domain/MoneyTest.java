package com.notclassic.shared.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void addsAndSubtractsInMinorUnits() {
        Money total = Money.xof(15_000).plus(Money.xof(2_500)).minus(Money.xof(1_000));
        assertThat(total).isEqualTo(Money.xof(16_500));
    }

    @Test
    void multipliesByQuantity() {
        assertThat(Money.of(2_550, CurrencyCode.EUR).times(3)).isEqualTo(Money.of(7_650, CurrencyCode.EUR));
    }

    @Test
    void refusesCurrencyMismatch() {
        assertThatThrownBy(() -> Money.xof(100).plus(Money.of(100, CurrencyCode.EUR)))
                .isInstanceOf(Money.CurrencyMismatchException.class);
    }

    @Test
    void computesRoundedPercentage() {
        assertThat(Money.xof(15_000).percentage(10)).isEqualTo(Money.xof(1_500));
        assertThat(Money.of(999, CurrencyCode.EUR).percentage(15)).isEqualTo(Money.of(150, CurrencyCode.EUR));
        assertThatThrownBy(() -> Money.xof(100).percentage(120)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void comparesAndPicksMinimum() {
        assertThat(Money.xof(500).min(Money.xof(300))).isEqualTo(Money.xof(300));
        assertThat(Money.xof(500).isGreaterThanOrEqual(Money.xof(500))).isTrue();
        assertThat(Money.xof(-1).isNegative()).isTrue();
        assertThat(Money.zero(CurrencyCode.EUR).amount()).isZero();
    }

    @Test
    void detectsOverflow() {
        assertThatThrownBy(() -> Money.xof(Long.MAX_VALUE).plus(Money.xof(1)))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void currencyExposesFractionDigits() {
        assertThat(CurrencyCode.XOF.fractionDigits()).isZero();
        assertThat(CurrencyCode.EUR.fractionDigits()).isEqualTo(2);
    }
}
