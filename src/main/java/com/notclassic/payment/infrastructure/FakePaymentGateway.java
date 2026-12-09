package com.notclassic.payment.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.payment.application.PaymentGateway;
import com.notclassic.payment.application.PaymentProperties;
import com.notclassic.shared.domain.Money;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prestataire simulé (dev / test, jamais en prod) : se comporte comme un vrai — page de paiement hébergée
 * (simulateur du front), notification signée HMAC-SHA256, interrogation serveur à serveur de l'état.
 * L'état vit en mémoire : un redémarrage de l'API oublie les paiements simulés en cours.
 */
@Component
@Profile("!prod")
public class FakePaymentGateway implements PaymentGateway {

    public static final String PROVIDER = "fake";
    public static final String SIGNATURE_HEADER = "x-fake-signature";

    private final PaymentProperties properties;
    private final ObjectMapper json;
    private final Map<String, Transaction> transactions = new ConcurrentHashMap<>();

    /** Transaction côté « prestataire ». */
    public record Transaction(String reference, String orderNumber, Money amount, String method, String returnUrl,
                              Instant expiresAt, Outcome outcome) {
    }

    public FakePaymentGateway(PaymentProperties properties, ObjectMapper json) {
        this.properties = properties;
        this.json = json;
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public Initiation initiate(PaymentRequest request) {
        String reference = "FAKE-" + UUID.randomUUID();
        transactions.put(reference, new Transaction(reference, request.orderNumber(), request.amount(),
                request.method().name(), request.returnUrl(), request.expiresAt(), Outcome.PENDING));
        return new Initiation(reference, properties.frontendUrl() + "/paiement/simulateur/" + reference);
    }

    @Override
    public String verifyWebhook(String body, Map<String, String> headers) {
        String signature = headers.get(SIGNATURE_HEADER);
        if (signature == null || !MessageDigest.isEqual(sign(body).getBytes(StandardCharsets.US_ASCII),
                signature.getBytes(StandardCharsets.US_ASCII))) {
            throw new InvalidWebhookException("Invalid fake gateway signature");
        }
        try {
            return json.readTree(body).path("reference").asText(null);
        } catch (Exception e) {
            throw new InvalidWebhookException("Unreadable notification");
        }
    }

    @Override
    public ProviderStatus fetchStatus(String reference) {
        Transaction t = transactions.get(reference);
        if (t == null) {
            return new ProviderStatus(Outcome.FAILED, null, "Unknown transaction", null);
        }
        Outcome outcome = t.outcome() == Outcome.PENDING && t.expiresAt() != null && Instant.now().isAfter(t.expiresAt())
                ? Outcome.EXPIRED : t.outcome();
        return new ProviderStatus(outcome, t.amount(), outcome == Outcome.FAILED ? "Declined by the customer" : null,
                "{\"reference\":\"" + reference + "\",\"outcome\":\"" + outcome + "\"}");
    }

    // ---------- Simulateur (page de paiement du « prestataire ») ----------

    public Optional<Transaction> find(String reference) {
        return Optional.ofNullable(transactions.get(reference));
    }

    /** Le client valide ou refuse sur la page simulée ; retourne la notification signée à envoyer au webhook. */
    public Optional<SignedNotification> complete(String reference, boolean approved) {
        return find(reference).filter(t -> t.outcome() == Outcome.PENDING).map(t -> {
            transactions.put(reference, new Transaction(t.reference(), t.orderNumber(), t.amount(), t.method(),
                    t.returnUrl(), t.expiresAt(), approved ? Outcome.SUCCEEDED : Outcome.FAILED));
            String body = "{\"reference\":\"" + reference + "\",\"event\":\"payment.updated\"}";
            return new SignedNotification(body, sign(body));
        });
    }

    public record SignedNotification(String body, String signature) {
    }

    public String sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }

    private String secret() {
        String s = properties.fake().webhookSecret();
        return s == null || s.isBlank() ? "dev-only-fake-gateway-secret" : s;
    }
}
