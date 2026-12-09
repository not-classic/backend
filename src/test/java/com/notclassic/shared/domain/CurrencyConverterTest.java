package com.notclassic.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrencyConverterTest {

    private final CurrencyConverter fx = new CurrencyConverter(CurrencyConverter.OFFICIAL_RATE);

    @Test
    void convertsAtTheFixedCfaRate() {
        assertThat(fx.convert(Money.xof(655_957), CurrencyCode.EUR)).isEqualTo(Money.of(100_000, CurrencyCode.EUR));
        assertThat(fx.convert(Money.xof(25_000), CurrencyCode.EUR)).isEqualTo(Money.of(3811, CurrencyCode.EUR)); // 38,11 €
        assertThat(fx.convert(Money.of(3500, CurrencyCode.EUR), CurrencyCode.XOF)).isEqualTo(Money.xof(22_958));
    }

    @Test
    void sameCurrencyAndNullAreUnchanged() {
        Money m = Money.xof(1500);
        assertThat(fx.convert(m, CurrencyCode.XOF)).isSameAs(m);
        assertThat(fx.convert(null, CurrencyCode.EUR)).isNull();
    }

    @Test
    void rateMustBePositive() {
        assertThatThrownBy(() -> new CurrencyConverter(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }
}
