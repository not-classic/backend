package com.notclassic.payment.infrastructure.fedapay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.payment.application.PaymentGateway;
import com.notclassic.shared.domain.Money;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Locale;
import java.util.Map;

/**
 * FedaPay comme prestataire Mobile Money du site (notclassic.payment.mobile-money-provider=fedapay) :
 * page de paiement hébergée, webhooks transaction.approved / declined / canceled, statut toujours redemandé à l'API.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FedaPayGateway implements PaymentGateway {

    public static final String PROVIDER = "fedapay";
    public static final String SIGNATURE_HEADER = "x-fedapay-signature";

    private final FedaPayService fedaPay;
    private final FedaPayProperties properties;
    private final ObjectMapper json;
    private final Clock clock;

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public Initiation initiate(PaymentRequest request) {
        FedaPayService.CreatedPayment created = fedaPay.createPayment(new FedaPayService.OrderPayment(
                request.orderNumber(), request.amount(), request.customerName(), request.email(), request.phone()));
        return new Initiation(String.valueOf(created.transactionId()), created.paymentUrl());
    }

    /** Signature vérifiée si fedapay.webhook-secret est renseigné ; renvoie l'id de transaction (entity.id). */
    @Override
    public String verifyWebhook(String body, Map<String, String> headers) {
        if (properties.verifiesSignatures()
                && !FedaPaySignature.isValid(headers.get(SIGNATURE_HEADER), body, properties.webhookSecret(), clock.instant())) {
            throw new InvalidWebhookException("Invalid X-FedaPay-Signature");
        }
        JsonNode event;
        try {
            event = json.readTree(body);
        } catch (Exception e) {
            throw new InvalidWebhookException("Unreadable FedaPay notification");
        }
        String name = event.path("name").asText("");
        JsonNode id = event.path("entity").path("id");
        if (!name.startsWith("transaction.") || !id.canConvertToLong()) {
            log.debug("FedaPay event {} ignored", name);
            return null;
        }
        log.info("FedaPay event {} for transaction {}", name, id.asLong());
        return id.asText();
    }

    @Override
    public ProviderStatus fetchStatus(String providerReference) {
        FedaPayService.TransactionStatus t = fedaPay.getTransactionStatus(Long.valueOf(providerReference));
        Outcome outcome = switch (t.status().toLowerCase(Locale.ROOT)) {
            case "approved", "transferred" -> Outcome.SUCCEEDED;
            case "declined" -> Outcome.FAILED;
            case "canceled", "cancelled" -> Outcome.CANCELED;
            case "expired" -> Outcome.EXPIRED;
            case "refunded" -> Outcome.FAILED;
            default -> Outcome.PENDING;
        };
        return new ProviderStatus(outcome, t.amount() < 0 ? null : Money.xof(t.amount()),
                outcome == Outcome.FAILED ? "FedaPay status: " + t.status() : null, t.raw());
    }
}
