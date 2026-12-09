package com.notclassic.payment.infrastructure.fedapay;

import com.fasterxml.jackson.databind.JsonNode;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client de l'API REST FedaPay v1 (encaissement XOF au Burkina Faso : Orange Money, Moov Money, Wave).
 * Authentification : en-tête {@code Authorization: Bearer <clé secrète>}.
 */
@Slf4j
@Service
public class FedaPayService {

    private final FedaPayProperties properties;
    private final RestClient http;

    /** Ce dont FedaPay a besoin d'une commande (vue du module payment ; l'entité Order reste au module ordering). */
    public record OrderPayment(String orderNumber, Money amount, String customerName, String email, String phone) {
    }

    /** Transaction créée et lien de paiement hébergé où rediriger le client. */
    public record CreatedPayment(Long transactionId, String paymentUrl) {
    }

    /** status officiel FedaPay : pending, approved, declined, canceled, refunded, transferred, expired… */
    public record TransactionStatus(Long id, String status, long amount, String raw) {
    }

    /** builder : celui de Spring Boot (délais spring.http.client.*), ou un builder simulé dans les tests. */
    public FedaPayService(FedaPayProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.http = builder.clone()
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .requestInitializer(request -> request.getHeaders().setBearerAuth(secretKey()))
                .build();
    }

    /**
     * Crée la transaction ({@code POST /transactions}) puis son lien de paiement ({@code POST /transactions/{id}/token}).
     * Montant en entier : le franc CFA n'a pas de sous-unité.
     */
    public CreatedPayment createPayment(OrderPayment order) {
        if (order.amount().currency() != CurrencyCode.XOF) {
            throw ApiException.unprocessable("payment.fedapay-currency", "FedaPay payments are made in XOF only.");
        }
        String[] names = splitName(order.customerName());
        Map<String, Object> phone = new LinkedHashMap<>();
        phone.put("number", order.phone());
        phone.put("country", "bf");
        Map<String, Object> customer = new LinkedHashMap<>();
        customer.put("firstname", names[0]);
        customer.put("lastname", names[1]);
        customer.put("email", order.email());
        customer.put("phone_number", phone);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("description", "Commande " + order.orderNumber() + " — NOT CLASSIC");
        body.put("amount", order.amount().amount());
        body.put("currency", Map.of("iso", "XOF"));
        body.put("callback_url", properties.callbackUrl());
        body.put("customer", customer);

        JsonNode created = call("create transaction", () -> http.post().uri("/transactions")
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class));
        JsonNode transaction = created.path("v1/transaction");
        if (!transaction.path("id").canConvertToLong()) {
            throw unavailable("FedaPay did not return a transaction id.");
        }
        long id = transaction.path("id").asLong();

        JsonNode token = call("create payment link", () -> http.post().uri("/transactions/{id}/token", id)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of()).retrieve().body(JsonNode.class));
        String url = token.path("url").asText(null);
        if (url == null || url.isBlank()) {
            throw unavailable("FedaPay did not return a payment link.");
        }
        log.info("FedaPay transaction {} created for order {} ({} XOF)", id, order.orderNumber(), order.amount().amount());
        return new CreatedPayment(id, url);
    }

    /** Statut officiel de la transaction ({@code GET /transactions/{id}}) : seule source de vérité avant de marquer PAID. */
    public TransactionStatus getTransactionStatus(Long fedaPayTransactionId) {
        JsonNode response = call("get transaction", () -> http.get().uri("/transactions/{id}", fedaPayTransactionId)
                .retrieve().body(JsonNode.class));
        JsonNode t = response.path("v1/transaction");
        return new TransactionStatus(t.path("id").asLong(fedaPayTransactionId), t.path("status").asText("unknown"),
                t.path("amount").asLong(-1), t.toString());
    }

    private String secretKey() {
        if (!properties.configured()) {
            throw ApiException.serviceUnavailable("payment.fedapay-not-configured",
                    "Mobile Money payment is not configured yet (FEDAPAY_SECRET_KEY).");
        }
        return properties.secretKey().trim();
    }

    private <T> T call(String what, java.util.function.Supplier<T> request) {
        try {
            T result = request.get();
            if (result == null) {
                throw unavailable("Empty FedaPay response (" + what + ").");
            }
            return result;
        } catch (RestClientResponseException e) {
            // Corps de réponse journalisé tronqué : jamais la clé (elle n'y figure pas)
            String detail = e.getResponseBodyAsString();
            log.warn("FedaPay {} failed: HTTP {} {}", what, e.getStatusCode().value(),
                    detail.length() > 500 ? detail.substring(0, 500) : detail);
            throw unavailable("FedaPay refused the request (HTTP " + e.getStatusCode().value() + ").");
        } catch (org.springframework.web.client.ResourceAccessException e) {
            log.warn("FedaPay {} unreachable: {}", what, e.getMessage());
            throw unavailable("FedaPay is unreachable, please try again.");
        }
    }

    static String[] splitName(String fullName) {
        String name = fullName == null ? "" : fullName.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            return new String[]{"Client", "NOT CLASSIC"};
        }
        int space = name.indexOf(' ');
        return space < 0 ? new String[]{name, name} : new String[]{name.substring(0, space), name.substring(space + 1)};
    }

    private static ApiException unavailable(String message) {
        return ApiException.serviceUnavailable("payment.fedapay-unavailable", message);
    }
}
