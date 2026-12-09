package com.notclassic.payment.infrastructure.fedapay;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * fedapay.* : clé secrète (sk_sandbox_… / sk_live_…), secret de signature des webhooks, URL de retour du client.
 * Valeurs lues dans l'environnement ou BACKEND/.env (jamais commité). La clé publique pk_… n'est pas utilisée côté
 * serveur (elle ne sert qu'au widget JavaScript de FedaPay, que ce site n'emploie pas : page de paiement hébergée).
 */
@ConfigurationProperties(prefix = "fedapay")
public record FedaPayProperties(String baseUrl, String secretKey, String webhookSecret, String callbackUrl) {

    public static final String SANDBOX_URL = "https://sandbox-api.fedapay.com/v1";

    public FedaPayProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? SANDBOX_URL : stripSlash(baseUrl.trim());
        callbackUrl = callbackUrl == null || callbackUrl.isBlank() ? "http://localhost:8080/api/payments/callback" : callbackUrl.trim();
    }

    public boolean configured() {
        return secretKey != null && !secretKey.isBlank();
    }

    public boolean verifiesSignatures() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
