package com.notclassic.payment.application;

import com.notclassic.ordering.application.OrderService;
import com.notclassic.ordering.application.OrderService.PayableOrder;
import com.notclassic.ordering.domain.OrderEvents.OrderCancelledEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderRefundedEvent;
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

/**
 * Paiements sans API de prestataire (les paiements en ligne seront réintégrés plus tard) :
 * <ul>
 *   <li>articles : paiement à la livraison ;</li>
 *   <li>billets : transfert Mobile Money vers le numéro de la marque, preuve envoyée par WhatsApp ;</li>
 * </ul>
 * dans les deux cas l'encaissement est validé à la main par l'admin au back-office.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    static final String COD_PROVIDER = "cod";
    static final String MANUAL_PROVIDER = "manual";

    private final PaymentRepository payments;
    private final OrderService orders;
    private final Clock clock;

    public record Started(Long paymentId, String method, String status, String paymentUrl, String orderStatus) {
    }

    public record PaymentState(String orderNumber, String orderStatus, Instant reservationExpiresAt, String paymentStatus,
                               String paymentMethod, String failureReason) {
    }

    // ---------- Choix du paiement par le client ----------

    public Started start(String number, String token, String rawMethod) {
        PayableOrder order = orders.payable(number, token);
        Payment.Method method = parse(rawMethod);
        if (!order.awaitingPayment()) {
            throw ApiException.conflict("payment.order-not-payable", "This order is no longer awaiting payment (" + order.status() + ").");
        }
        if (order.reservationExpiresAt() != null && !order.reservationExpiresAt().isAfter(clock.instant())) {
            throw ApiException.conflict("payment.order-expired", "The 15-minute reservation has expired: please order again.");
        }
        if (!order.allowedMethods().contains(method.name())) {
            throw ApiException.unprocessable("payment.method-not-allowed",
                    "This payment method is not available yet for this order.");
        }
        String provider = method == Payment.Method.CASH_ON_DELIVERY ? COD_PROVIDER : MANUAL_PROVIDER;
        Payment p = payments.save(new Payment(order.id(), method, provider, order.total(), null));
        p.awaitProvider(null, null); // encaissement à valider par l'admin
        orders.confirmDeferredPayment(order.id());
        log.info("Order {}: {} chosen, awaiting manual validation", order.number(), method);
        return new Started(p.getId(), method.name(), p.getStatus().name(), null, "CONFIRMEE");
    }

    // ---------- Validation de l'encaissement (back-office) ----------

    /** Paiement à la livraison encaissé ou transfert Mobile Money reçu : le paiement est confirmé, la commande payée. */
    public Payment markReceived(Long orderId) {
        Payment p = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .filter(Payment::isPending)
                .orElseThrow(() -> ApiException.conflict("payment.nothing-pending", "No payment is awaiting validation for this order."));
        p.confirm(clock.instant(), null);
        orders.markPaymentReceived(orderId, p.getMethod().name());
        return p;
    }

    // ---------- Suivi ----------

    @Transactional(readOnly = true)
    public PaymentState state(String number, String token) {
        PayableOrder order = orders.payable(number, token);
        Payment last = payments.findFirstByOrderIdOrderByCreatedAtDesc(order.id()).orElse(null);
        return new PaymentState(order.number(), order.status().name(), order.reservationExpiresAt(),
                last == null ? null : last.getStatus().name(), last == null ? null : last.getMethod().name(), null);
    }

    // ---------- Réactions au cycle de vie de la commande (même transaction) ----------

    @EventListener
    public void onOrderCancelled(OrderCancelledEvent event) {
        payments.findAllByOrderIdOrderByCreatedAtDesc(event.orderId()).stream().filter(Payment::isPending).forEach(Payment::expire);
    }

    @EventListener
    public void onOrderRefunded(OrderRefundedEvent event) {
        payments.findAllByOrderIdOrderByCreatedAtDesc(event.orderId()).stream()
                .filter(p -> p.getStatus() == Payment.Status.CONFIRME).forEach(Payment::refund);
    }

    private static Payment.Method parse(String raw) {
        try {
            return Payment.Method.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.unprocessable("payment.unknown-method", "Unknown payment method.");
        }
    }
}
