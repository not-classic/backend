package com.notclassic.ordering.application;

import com.notclassic.content.application.SettingsService;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Texts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Règles du checkout, toutes paramétrables dans site_setting (aucune en dur) :
 * devise selon le pays, moyens de paiement selon le pays (RG-08), paiement à la livraison, durée de réservation.
 */
@Component
@RequiredArgsConstructor
public class CheckoutPolicy {

    public static final String ORANGE_MONEY = "ORANGE_MONEY";
    public static final String MOOV_MONEY = "MOOV_MONEY";
    public static final String WAVE = "WAVE";
    public static final String CARD = "CARD";
    public static final String CASH_ON_DELIVERY = "CASH_ON_DELIVERY";

    private final SettingsService settings;

    /** XOF dans la zone UEMOA (checkout.xof.countries), sinon la devise internationale (EUR). */
    public CurrencyCode currencyFor(String countryCode) {
        List<String> xof = settings.getList("checkout.xof.countries");
        if (xof.isEmpty() ? "BF".equals(countryCode) : xof.contains(countryCode)) {
            return CurrencyCode.XOF;
        }
        return settings.find("currency.international").map(CurrencyCode::valueOf).orElse(CurrencyCode.EUR);
    }

    public CurrencyConverter converter() {
        return new CurrencyConverter(settings.getDecimal("currency.rate.XOF_EUR", CurrencyConverter.OFFICIAL_RATE));
    }

    public Duration reservationDuration() {
        return Duration.ofMinutes(settings.find("order.reservation.minutes").filter(v -> v.matches("^\\d{1,3}$"))
                .map(Integer::parseInt).filter(m -> m >= 5).orElse(15));
    }

    /** Mobile Money dans les pays configurés, carte partout, paiement à la livraison si toutes ses conditions sont réunies. */
    public List<String> paymentMethods(String countryCode, String city, boolean methodAllowsCashOnDelivery) {
        List<String> methods = new ArrayList<>();
        if (settings.getList("payment.mobile-money.countries").contains(countryCode)) {
            methods.addAll(mobileMoneyMethods());
        }
        methods.add(CARD);
        if (cashOnDeliveryAllowed(city, methodAllowsCashOnDelivery)) {
            methods.add(CASH_ON_DELIVERY);
        }
        return methods;
    }

    /** Opérateurs proposés (réglage payment.mobile-money.methods), dans l'ordre affiché ; Orange et Moov par défaut. */
    List<String> mobileMoneyMethods() {
        List<String> configured = settings.find("payment.mobile-money.methods").isPresent()
                ? settings.getList("payment.mobile-money.methods") : List.of(ORANGE_MONEY, MOOV_MONEY);
        return configured.stream().filter(MOBILE_MONEY::contains).distinct().toList();
    }

    private static final List<String> MOBILE_MONEY = List.of(ORANGE_MONEY, MOOV_MONEY, WAVE);

    boolean cashOnDeliveryAllowed(String city, boolean methodAllowsCashOnDelivery) {
        if (!methodAllowsCashOnDelivery || !settings.getBoolean("checkout.cod.enabled", false)) {
            return false;
        }
        List<String> cities = settings.getList("checkout.cod.cities");
        String normalized = Texts.normalizeKey(city);
        return cities.isEmpty() || cities.stream().anyMatch(c -> Texts.normalizeKey(c).equals(normalized));
    }
}
