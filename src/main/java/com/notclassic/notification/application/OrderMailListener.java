package com.notclassic.notification.application;

import com.notclassic.notification.domain.Notification;
import com.notclassic.notification.infrastructure.NotificationRepository;
import com.notclassic.ordering.domain.OrderEvents.OrderConfirmedEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderPaidEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderShippedEvent;
import com.notclassic.ordering.domain.OrderKind;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Effets de bord e-mail de la commande (décision n° 9) : après validation de la transaction et hors du fil
 * de la requête, pour qu'un serveur SMTP lent ou en panne ne bloque ni n'annule jamais un paiement.
 */
@Component
@RequiredArgsConstructor
public class OrderMailListener {

    private final NotificationService mails;
    private final NotificationRepository notifications;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaid(OrderPaidEvent event) {
        // L'équipe a déjà été alertée à la commande ; le client reçoit son reçu (articles) ou ses billets valables
        mails.sendForOrder(event.orderId(), event.kind() == OrderKind.TICKETS
                ? Notification.Type.TICKETS_ISSUED : Notification.Type.PAYMENT_CONFIRMED);
    }

    /** Paiement à la livraison choisi, ou réservation de billets : confirmation au client, alerte à l'équipe. */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onConfirmed(OrderConfirmedEvent event) {
        mails.sendForOrder(event.orderId(), event.kind() == OrderKind.TICKETS
                ? Notification.Type.TICKETS_RESERVED : Notification.Type.ORDER_CREATED);
        mails.sendForOrder(event.orderId(), Notification.Type.ADMIN_NEW_ORDER);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onShipped(OrderShippedEvent event) {
        mails.sendForOrder(event.orderId(), Notification.Type.ORDER_SHIPPED);
    }

    /** Réessai des e-mails en échec (serveur SMTP indisponible…), jusqu'à MAX_ATTEMPTS. */
    @Scheduled(fixedDelayString = "${notclassic.mail.retry-interval:PT5M}", initialDelayString = "PT2M")
    public void retryFailed() {
        notifications.findTop50ByStatusAndAttemptsLessThanOrderByCreatedAtAsc(Notification.Status.FAILED, Notification.MAX_ATTEMPTS)
                .stream().filter(n -> n.getOrderId() != null)
                .forEach(n -> mails.sendForOrder(n.getOrderId(), n.getType()));
    }
}
