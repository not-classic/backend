package com.notclassic.shipping.application;

import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.shared.domain.Money;
import com.notclassic.shipping.domain.ShippingMethod;
import com.notclassic.shipping.domain.ShippingZone;
import com.notclassic.shipping.infrastructure.ShippingMethodRepository;
import com.notclassic.shipping.infrastructure.ShippingZoneRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * API publique de la livraison (RG-08) : la zone la plus spécifique couvrant l'adresse fixe les modes proposés ;
 * frais convertis dans la devise de la commande, gratuits au-dessus du seuil du mode.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShippingService {

    private final ShippingZoneRepository zones;
    private final ShippingMethodRepository methods;

    public record ShippingOption(Long id, String code, String name, String zoneName, Money fee, Money baseFee,
                                 Money freeAbove, boolean free, int minDays, int maxDays, boolean cashOnDelivery) {
    }

    public Optional<ShippingZone> zoneFor(String countryCode, String city) {
        return zones.findAllByActiveTrueOrderByPositionAscIdAsc().stream()
                .filter(z -> z.covers(countryCode, city))
                .filter(z -> z.getMethods().stream().anyMatch(ShippingMethod::isActive))
                .findFirst();
    }

    /** Modes de la zone couvrant l'adresse, frais calculés pour ce sous-total (dans la devise de la commande). */
    public List<ShippingOption> options(String countryCode, String city, Money subtotal, CurrencyConverter converter,
                                        Locale locale) {
        return zoneFor(countryCode, city)
                .map(z -> z.getMethods().stream().filter(ShippingMethod::isActive)
                        .map(m -> option(m, subtotal, converter, locale)).toList())
                .orElse(List.of());
    }

    /** Le mode choisi doit appartenir à la zone de l'adresse (le client ne choisit pas un tarif d'une autre zone). */
    public ShippingOption choose(Long methodId, String countryCode, String city, Money subtotal,
                                 CurrencyConverter converter, Locale locale) {
        return options(countryCode, city, subtotal, converter, locale).stream()
                .filter(o -> o.id().equals(methodId)).findFirst()
                .orElseThrow(() -> ApiException.unprocessable("shipping.method-unavailable",
                        "This delivery method is not available for this address."));
    }

    public Optional<String> methodName(Long methodId, Locale locale) {
        return methods.findById(methodId).map(m -> LocalizedText.resolve(m.getName(), locale));
    }

    static ShippingOption option(ShippingMethod m, Money subtotal, CurrencyConverter converter, Locale locale) {
        CurrencyCode currency = subtotal.currency();
        Money fee = converter.convert(m.fee(), currency);
        Money freeAbove = converter.convert(m.freeAbove(), currency);
        boolean free = freeAbove != null && subtotal.isGreaterThanOrEqual(freeAbove);
        return new ShippingOption(m.getId(), m.getCode(), LocalizedText.resolve(m.getName(), locale),
                LocalizedText.resolve(m.getZone().getName(), locale), free ? Money.zero(currency) : fee, fee, freeAbove,
                free, m.getMinDays(), m.getMaxDays(), m.isCashOnDelivery());
    }
}
