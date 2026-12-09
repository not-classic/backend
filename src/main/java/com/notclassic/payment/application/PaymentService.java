package com.notclassic.payment.application;

import com.notclassic.ordering.application.OrderService;
import com.notclassic.ordering.application.OrderService.PayableOrder;
import com.notclassic.ordering.domain.OrderEvents.OrderCancelledEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderDeliveredEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderRefundedEvent;
import com.notclassic.payment.application.PaymentGateway.Initiation;
import com.notclassic.payment.application.PaymentGateway.InvalidWebhookException;
import com.notclassic.payment.application.PaymentGateway.PaymentRequest;
import com.notclassic.payment.application.PaymentGateway.ProviderStatus;
import com.notclassic.payment.domain.Payment;
import com.notclassic.payment.infrastructure.PaymentRepository;
import com.notclassic.shared.api.ApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * Paiement (UC10) : initiation chez le prestataire, webhooks signés et idempotents (clé provider_reference),
 * vérification serveur à serveur avant toute confirmation, paiement à la livraison.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    static final String COD_PROVIDER = "cod";

    private final PaymentRepository payments;
    private final PaymentGatewayResolver gateways;
    private final OrderService orders;
    private final PaymentProperties properties;
    private final Clock clock;

    public record Started(Long paymentId, String method, String status, String paymentUrl, String orderStatus,
                          String providerReference, String provider) {

        Started(Long paymentId, String method, String status, String paymentUrl, String orderStatus) {
            this(paymentId, method, status, paymentUrl, orderStatus, null, null);
        }
    }

    public record PaymentState(String orderNumber, String orderStatus, Instant reservationExpiresAt, String paymentStatus,
                               String paymentMethod, String failureReason) {
    }

    // ---------- Initiation ----------

    public Started start(String number, String token, String rawMethod) {
        return start(number, token, rawMethod, null);
    }

    /** forcedProvider : impose un prestataire (ex. « fedapay » pour /api/payments/init), sinon routage par moyen de paiement. */
    public Started start(String number, String token, String rawMethod, String forcedProvider) {
        PayableOrder order = orders.payable(number, token);
        Payment.Method method = parse(rawMethod);
        if (!order.awaitingPayment()) {
            throw ApiException.conflict("payment.order-not-payable", "This order is no longer awaiting payment (" + order.status() + ").");
        }
        Instant now = clock.instant();
        if (order.reservationExpiresAt() != null && !order.reservationExpiresAt().isAfter(now)) {
            throw ApiException.conflict("payment.order-expired", "The 15-minute reservation has expired: please order again.");
        }
        if (!order.allowedMethods().contains(method.name())) {
            throw ApiException.unprocessable("payment.method-not-allowed", "This payment method is not available for this order.");
        }

        if (method == Payment.Method.CASH_ON_DELIVERY) {
            Payment p = payments.save(new Payment(order.id(), method, COD_PROVIDER, order.total(), null));
            p.awaitProvider(null, null); // encaissé à la livraison
            orders.confirmCashOnDelivery(order.id());
            return new Started(p.getId(), method.name(), p.getStatus().name(), null, "CONFIRMEE");
        }

        PaymentGateway gateway = forcedProvider == null ? gateways.forMethod(method)
                : gateways.byProvider(forcedProvider).orElseThrow(() -> ApiException.serviceUnavailable(
                        "payment.provider-unavailable", "This payment method is temporarily unavailable."));
        Payment p = payments.saveAndFlush(new Payment(order.id(), method, gateway.provider(), order.total(),
                order.reservationExpiresAt()));
        Initiation init = gateway.initiate(new PaymentRequest(p.getId(), order.number(), order.total(), method,
                order.email(), order.customerName(), order.phone(), order.locale(), properties.frontendUrl() + "/commande/" + order.number(),
                properties.apiUrl() + "/api/v1/webhooks/payments/" + gateway.provider(), order.reservationExpiresAt()));
        p.awaitProvider(init.providerReference(), init.paymentUrl());
        log.info("Payment {} started for order {} via {} ({})", p.getId(), order.number(), gateway.provider(), method);
        return new Started(p.getId(), method.name(), p.getStatus().name(), init.paymentUrl(), order.status().name(),
                init.providerReference(), gateway.provider());
    }

    // ---------- Webhooks ----------

    /** Notification du prestataire : signature vérifiée (401 sinon), puis état redemandé au prestataire. */
    public void handleWebhook(String provider, String body, Map<String, String> headers) {
        PaymentGateway gateway = gateways.byProvider(provider)
                .orElseThrow(() -> ApiException.notFound("payment.unknown-provider", "Unknown payment provider."));
        String reference;
        try {
            reference = gateway.verifyWebhook(body, headers);
        } catch (InvalidWebhookException e) {
            log.warn("Rejected {} webhook: {}", provider, e.getMessage());
            throw ApiException.unauthorized("payment.invalid-signature", "Invalid webhook signature.");
        }
        if (reference == null || reference.isBlank()) {
            log.debug("{} webhook without payment reference: acknowledged, ignored", provider);
            return;
        }
        reconcile(gateway, reference);
    }

    /**
     * Retour du client depuis la page du prestataire (callback) : l'état est redemandé au prestataire (le paramètre
     * status de l'URL n'est jamais cru) ; retourne le numéro de commande pour rediriger vers sa page de suivi.
     */
    public java.util.Optional<String> reconcileReference(String provider, String reference) {
        PaymentGateway gateway = gateways.byProvider(provider)
                .orElseThrow(() -> ApiException.notFound("payment.unknown-provider", "Unknown payment provider."));
        java.util.Optional<Payment> payment = payments.findForUpdate(provider, reference);
        if (payment.isEmpty()) {
            return java.util.Optional.empty();
        }
        reconcile(gateway, reference);
        return java.util.Optional.of(orders.payable(payment.get().getOrderId()).number());
    }

    /** Statut public d'un paiement (PENDING, PAID, FAILED, CANCELED). */
    @Transactional(readOnly = true)
    public java.util.Optional<Payment> find(String provider, String reference) {
        return payments.findByProviderAndProviderReference(provider, reference);
    }

    /** Idempotent : une notification rejouée ou en double ne modifie rien une fois le paiement tranché. */
    void reconcile(PaymentGateway gateway, String reference) {
        Payment p = payments.findForUpdate(gateway.provider(), reference).orElse(null);
        if (p == null) {
            log.warn("Webhook for unknown {} transaction {}", gateway.provider(), reference);
            return;
        }
        if (!p.isPending()) {
            log.debug("Webhook for payment {} already {}: ignored", p.getId(), p.getStatus());
            return;
        }
        ProviderStatus status = gateway.fetchStatus(reference);
        switch (status.outcome()) {
            case PENDING -> {
            }
            case FAILED -> p.fail(status.reason() == null ? "Declined" : status.reason(), status.rawPayload());
            case CANCELED -> p.cancel(status.rawPayload());
            case EXPIRED -> p.expire();
            case SUCCEEDED -> {
                if (status.amount() == null || !status.amount().equals(p.amount())) {
                    p.fail("Amount mismatch: expected " + p.amount() + ", provider reported " + status.amount(), status.rawPayload());
                    log.error("Payment {}: amount mismatch ({} vs {})", p.getId(), p.amount(), status.amount());
                } else if (orders.markPaid(p.getOrderId(), p.getMethod().name())) {
                    p.confirm(clock.instant(), status.rawPayload());
                } else {
                    // Payé alors que la commande avait expiré ou était déjà payée : à rembourser manuellement
                    p.fail("PAID_AFTER_ORDER_CLOSED: refund required", status.rawPayload());
                    log.error("Payment {} succeeded but order {} no longer awaited payment: refund required", p.getId(), p.getOrderId());
                }
            }
        }
    }

    // ---------- Suivi ----------

    /** Dernière interrogation du prestataire par paiement : au plus une toutes les RECHECK_INTERVAL. */
    private final java.util.Map<Long, Instant> lastProviderCheck = new java.util.concurrent.ConcurrentHashMap<>();
    static final java.time.Duration RECHECK_INTERVAL = java.time.Duration.ofSeconds(5);

    /**
     * Suivi de la commande (sondé toutes les 3 s par la page de confirmation). Un paiement en attente chez un vrai
     * prestataire est revérifié auprès de lui (au plus toutes les 5 s) : la commande est confirmée même si le client
     * a payé dans le widget, fermé la page avant le retour, ou si le webhook n'arrive pas (développement local).
     */
    public PaymentState state(String number, String token) {
        PayableOrder order = orders.payable(number, token);
        Payment pending = payments.findFirstByOrderIdOrderByCreatedAtDesc(order.id()).orElse(null);
        if (pending != null && pending.isPending() && pending.getProviderReference() != null
                && !COD_PROVIDER.equals(pending.getProvider()) && order.awaitingPayment()) {
            Instant now = clock.instant();
            Instant previous = lastProviderCheck.get(pending.getId());
            if (previous == null || !previous.plus(RECHECK_INTERVAL).isAfter(now)) {
                lastProviderCheck.put(pending.getId(), now);
                gateways.byProvider(pending.getProvider()).ifPresent(g -> {
                    try {
                        reconcile(g, pending.getProviderReference());
                    } catch (RuntimeException e) {
                        log.debug("Status re-check of payment {} failed: {}", pending.getId(), e.getMessage());
                    }
                });
            }
        }
        if (lastProviderCheck.size() > 10_000) {
            lastProviderCheck.clear();
        }
        order = orders.payable(order.id());
        Payment last = payments.findFirstByOrderIdOrderByCreatedAtDesc(order.id()).orElse(null);
        return new PaymentState(order.number(), order.status().name(), order.reservationExpiresAt(),
                last == null ? null : last.getStatus().name(), last == null ? null : last.getMethod().name(),
                last == null ? null : last.getStatus() == Payment.Status.ECHOUE ? "DECLINED"
                        : last.getStatus() == Payment.Status.ANNULE ? "CANCELED" : null);
    }

    // ---------- Réactions au cycle de vie de la commande (même transaction) ----------

    @EventListener
    public void onOrderCancelled(OrderCancelledEvent event) {
        payments.findAllByOrderIdOrderByCreatedAtDesc(event.orderId()).stream().filter(Payment::isPending).forEach(Payment::expire);
    }

    @EventListener
    public void onOrderRefunded(OrderRefundedEvent event) {
        // Le remboursement chez le prestataire reste une opération manuelle (tableau de bord du prestataire)
        payments.findAllByOrderIdOrderByCreatedAtDesc(event.orderId()).stream()
                .filter(p -> p.getStatus() == Payment.Status.CONFIRME).forEach(Payment::refund);
    }

    /** Paiement à la livraison : encaissé quand la commande est livrée. */
    @EventListener
    public void onOrderDelivered(OrderDeliveredEvent event) {
        payments.findAllByOrderIdOrderByCreatedAtDesc(event.orderId()).stream()
                .filter(p -> p.getMethod() == Payment.Method.CASH_ON_DELIVERY && p.isPending())
                .forEach(p -> p.confirm(clock.instant(), null));
    }

    private static Payment.Method parse(String raw) {
        try {
            return Payment.Method.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.unprocessable("payment.unknown-method", "Unknown payment method.");
        }
    }
}
