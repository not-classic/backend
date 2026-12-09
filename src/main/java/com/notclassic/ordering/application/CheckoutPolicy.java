package com.notclassic.ordering.application;

import com.notclassic.content.application.SettingsService;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Texts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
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

    /** Transfert Mobile Money manuel vers le numéro de la marque (billets). */
    public static final String MOBILE_MONEY_TRANSFER = "MOBILE_MONEY_TRANSFER";

    /**
     * Articles : paiement à la livraison uniquement (aucune API de paiement pour l'instant), si le mode de livraison
     * et la ville le permettent. Les paiements en ligne (Mobile Money, carte) seront réintégrés plus tard.
     */
    public List<String> paymentMethods(String countryCode, String city, boolean methodAllowsCashOnDelivery) {
        return cashOnDeliveryAllowed(city, methodAllowsCashOnDelivery) ? List.of(CASH_ON_DELIVERY) : List.of();
    }

    /** Billets : transfert Mobile Money puis validation par l'admin (preuve envoyée par WhatsApp). */
    public List<String> ticketPaymentMethods() {
        return List.of(MOBILE_MONEY_TRANSFER);
    }

    /** Numéro Mobile Money qui reçoit les paiements des billets (et la preuve par WhatsApp). */
    public String transferNumber() {
        return settings.find("payment.transfer.number").filter(v -> !v.isBlank()).orElse("+226 64 28 72 23");
    }

    /** Délai pour payer une réservation de billets avant son annulation automatique. */
    public Duration ticketReservationDuration() {
        return Duration.ofHours(settings.find("tickets.reservation.hours").filter(v -> v.matches("^\\d{1,3}$"))
                .map(Integer::parseInt).filter(h -> h >= 1).orElse(48));
    }

    boolean cashOnDeliveryAllowed(String city, boolean methodAllowsCashOnDelivery) {
        if (!methodAllowsCashOnDelivery || !settings.getBoolean("checkout.cod.enabled", false)) {
            return false;
        }
        List<String> cities = settings.getList("checkout.cod.cities");
        String normalized = Texts.normalizeKey(city);
        return cities.isEmpty() || cities.stream().anyMatch(c -> Texts.normalizeKey(c).equals(normalized));
    }
}
