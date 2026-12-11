package com.notclassic.studio.domain;

import com.notclassic.shared.domain.Money;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StudioPricingTest {

    static PrintZone zone(long id, String code, long extra) {
        PrintZone z = new PrintZone();
        ReflectionTestUtils.setField(z, "id", id);
        z.setCode(code);
        z.setName(Map.of("fr", code));
        z.setExtraPriceMinor(extra);
        return z;
    }

    static Design design(long id, boolean premium, long extra) {
        Design d = new Design();
        ReflectionTestUtils.setField(d, "id", id);
        d.setName(java.util.Map.of("fr", "D" + id));
        d.setPremium(premium);
        d.setExtraPriceMinor(extra);
        return d;
    }

    @Test
    void addsBasePriceZoneExtrasAndPremiumDesignsOnly() {
        // RG-02 : 12 000 + poitrine 3 000 + dos 5 000 + design premium 3 000 (le non premium à 2 000 est ignoré)
        var quote = StudioPricing.quote(Money.xof(12_000), List.of(
                new StudioPricing.Line(zone(1, "CHEST_CENTER", 3_000), design(10, true, 3_000)),
                new StudioPricing.Line(zone(2, "BACK", 5_000), design(11, false, 2_000))));

        assertThat(quote.total()).isEqualTo(Money.xof(23_000));
        assertThat(quote.zoneExtras()).containsExactly(Money.xof(3_000), Money.xof(5_000));
        assertThat(quote.designExtras()).containsExactly(Money.xof(3_000), Money.xof(0));
        assertThat(quote.base()).isEqualTo(Money.xof(12_000));
    }

    @Test
    void samePremiumDesignOnTwoZonesIsChargedTwice() {
        Design premium = design(10, true, 2_500);
        var quote = StudioPricing.quote(Money.xof(10_000), List.of(
                new StudioPricing.Line(zone(1, "SLEEVE_LEFT", 1_500), premium),
                new StudioPricing.Line(zone(2, "SLEEVE_RIGHT", 1_500), premium)));
        assertThat(quote.total()).isEqualTo(Money.xof(18_000));
    }

    @Test
    void designCompatibilityAndAspectRatio() {
        PrintZone chest = zone(1, "CHEST_CENTER", 0);
        PrintZone sleeve = zone(2, "SLEEVE_LEFT", 0);
        Design d = design(10, false, 0);
        d.getZones().add(chest);
        assertThat(d.isCompatibleWith(chest)).isTrue();
        assertThat(d.isCompatibleWith(sleeve)).isFalse();
        assertThat(d.aspectRatio()).isEqualTo(1.0);
        d.setWidthPx(1146);
        d.setHeightPx(314);
        assertThat(d.aspectRatio()).isGreaterThan(3.6);
        assertThat(PrintZone.isValidRect(0.36, 0.27, 0.28, 0.32)).isTrue();
        assertThat(PrintZone.isValidRect(0.8, 0.2, 0.3, 0.1)).isFalse();
    }
}
