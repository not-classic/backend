package com.notclassic.promotion.domain;

import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Money;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PromoCodeTest {

    private final Instant now = Instant.parse("2026-12-09T10:00:00Z");
    private final CurrencyConverter fx = new CurrencyConverter(CurrencyConverter.OFFICIAL_RATE);

    private PromoCode percent(String value) {
        PromoCode p = new PromoCode();
        p.setCode("MINDSET10");
        p.setType(PromoCode.Type.PERCENTAGE);
        p.setValue(new BigDecimal(value));
        return p;
    }

    @Test
    void percentageDiscountIsRounded() {
        assertThat(percent("10").discountOn(Money.xof(25000), fx)).isEqualTo(Money.xof(2500));
        assertThat(percent("12.5").discountOn(Money.xof(999), fx)).isEqualTo(Money.xof(125));
    }

    @Test
    void fixedAmountIsConvertedAndCappedAtSubtotal() {
        PromoCode p = new PromoCode();
        p.setType(PromoCode.Type.FIXED_AMOUNT);
        p.setValue(new BigDecimal("5000"));
        p.setCurrency("XOF");
        assertThat(p.discountOn(Money.xof(3000), fx)).isEqualTo(Money.xof(3000));
        // 5 000 F CFA ≈ 7,62 € pour une commande internationale
        assertThat(p.discountOn(Money.of(10000, CurrencyCode.EUR), fx)).isEqualTo(Money.of(762, CurrencyCode.EUR));
    }

    @Test
    void validityRulesRg09() {
        PromoCode p = percent("10");
        assertThat(p.check(Money.xof(10000), now, fx)).isNull();

        p.setValidFrom(now.plusSeconds(60));
        assertThat(p.check(Money.xof(10000), now, fx)).isEqualTo(PromoCode.Rejection.NOT_STARTED);
        p.setValidFrom(null);
        p.setValidUntil(now);
        assertThat(p.check(Money.xof(10000), now, fx)).isEqualTo(PromoCode.Rejection.EXPIRED);
        p.setValidUntil(null);

        p.setMinOrderAmountMinor(20000L);
        assertThat(p.check(Money.xof(19999), now, fx)).isEqualTo(PromoCode.Rejection.MIN_ORDER);
        assertThat(p.check(Money.xof(20000), now, fx)).isNull();

        p.setMaxUses(1);
        p.recordUse();
        assertThat(p.check(Money.xof(20000), now, fx)).isEqualTo(PromoCode.Rejection.EXHAUSTED);

        p.setActive(false);
        assertThat(p.check(Money.xof(20000), now, fx)).isEqualTo(PromoCode.Rejection.INACTIVE);
        assertThat(ReflectionTestUtils.getField(p, "usedCount")).isEqualTo(1);
    }

    @Test
    void codesAreNormalized() {
        assertThat(PromoCode.normalize("  mindset10 ")).isEqualTo("MINDSET10");
    }
}
