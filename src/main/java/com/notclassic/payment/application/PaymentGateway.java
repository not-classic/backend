package com.notclassic.payment.application;

import com.notclassic.payment.domain.Payment;
import com.notclassic.shared.domain.Money;

import java.time.Instant;
import java.util.Map;

/**
 * Prestataire de paiement (Strategy, décision n° 7). Implémentations : FakePaymentGateway (dev / test),
 * MobileMoneyGateway (agrégateur BF), StripeGateway (carte). Choisie par {@link PaymentGatewayResolver}.
 */
public interface PaymentGateway {

    /** Identifiant stocké dans payment.provider et utilisé dans l'URL du webhook. */
    String provider();

    /** Crée la transaction chez le prestataire et renvoie l'URL de la page de paiement hébergée. */
    Initiation initiate(PaymentRequest request);

    /**
     * Vérifie la signature de la notification et en extrait la référence ; lève InvalidWebhookException sinon.
     * Retourne null pour un événement sans rapport avec un paiement (accusé de réception sans traitement).
     */
    String verifyWebhook(String body, Map<String, String> headers);

    /** Appel serveur à serveur : on ne croit jamais le contenu du webhook, on redemande l'état au prestataire. */
    ProviderStatus fetchStatus(String providerReference);

    /** customerName / phone : identité de l'acheteur, transmise au prestataire (pré-remplissage, Mobile Money). */
    record PaymentRequest(Long paymentId, String orderNumber, Money amount, Payment.Method method, String email,
                          String customerName, String phone, String locale, String returnUrl, String notifyUrl,
                          Instant expiresAt) {
    }

    record Initiation(String providerReference, String paymentUrl) {
    }

    enum Outcome { PENDING, SUCCEEDED, FAILED, CANCELED, EXPIRED }

    record ProviderStatus(Outcome outcome, Money amount, String reason, String rawPayload) {
    }

    class InvalidWebhookException extends RuntimeException {
        public InvalidWebhookException(String message) {
            super(message);
        }
    }
}
