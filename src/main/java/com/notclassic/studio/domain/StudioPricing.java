package com.notclassic.studio.domain;

import com.notclassic.shared.domain.Money;

import java.util.List;

/**
 * Calcul du prix d'une création (RG-02), toujours côté serveur :
 * prix = garmentType.customBasePrice + Σ zone.extraPrice + Σ design.extraPrice (si premium).
 */
public final class StudioPricing {

    private StudioPricing() {
    }

    public record Line(PrintZone zone, Design design) {
    }

    public record Quote(Money base, List<Money> zoneExtras, List<Money> designExtras, Money total) {
    }

    public static Quote quote(Money basePrice, List<Line> lines) {
        List<Money> zoneExtras = lines.stream().map(l -> l.zone().extraPrice()).toList();
        List<Money> designExtras = lines.stream().map(l -> l.design().surcharge()).toList();
        Money total = basePrice;
        for (Money m : zoneExtras) {
            total = total.plus(m);
        }
        for (Money m : designExtras) {
            total = total.plus(m);
        }
        return new Quote(basePrice, zoneExtras, designExtras, total);
    }
}
