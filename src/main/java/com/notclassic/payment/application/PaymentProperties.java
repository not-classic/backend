package com.notclassic.payment.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * notclassic.payment.* : prestataire par famille de moyens (fake | cinetpay | stripe), URL du site (retour
 * après paiement) et de l'API (webhooks), secrets des prestataires (variables d'environnement, jamais commités).
 */
@ConfigurationProperties(prefix = "notclassic.payment")
public record PaymentProperties(String mobileMoneyProvider, String cardProvider, String frontendUrl, String apiUrl,
                                Fake fake, CinetPay cinetpay, Stripe stripe) {

    public PaymentProperties {
        mobileMoneyProvider = mobileMoneyProvider == null || mobileMoneyProvider.isBlank() ? "fake" : mobileMoneyProvider;
        cardProvider = cardProvider == null || cardProvider.isBlank() ? "fake" : cardProvider;
        frontendUrl = trimSlash(frontendUrl == null ? "http://localhost:5173" : frontendUrl);
        apiUrl = trimSlash(apiUrl == null ? "http://localhost:8080" : apiUrl);
        fake = fake == null ? new Fake(null) : fake;
        cinetpay = cinetpay == null ? new CinetPay(null, null, null, null) : cinetpay;
        stripe = stripe == null ? new Stripe(null, null, null) : stripe;
    }

    /** Secret HMAC des notifications simulées (dev / test uniquement). */
    public record Fake(String webhookSecret) {
    }

    public record CinetPay(String apiKey, String siteId, String secretKey, String baseUrl) {
    }

    public record Stripe(String secretKey, String webhookSecret, String baseUrl) {
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
