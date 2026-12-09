package com.notclassic.ordering.domain;

import java.util.List;

/**
 * Événements de domaine de la commande, publiés via ApplicationEventPublisher (décision n° 9).
 * Les effets de bord (e-mails, ordre fournisseur, stats) les écoutent en {@code @TransactionalEventListener(AFTER_COMMIT)}.
 */
public final class OrderEvents {

    private OrderEvents() {
    }

    /** Places achetées dans une ligne de billets (includedVariantId : taille de l'article inclus). */
    public record TicketLine(Long orderItemId, Long tierId, Long includedVariantId, int quantity) {
    }

    /**
     * Paiement confirmé par le prestataire : commande PAYEE. Pour une commande de billets, porte de quoi émettre
     * les billets nominatifs (titulaire = acheteur) dans la même transaction.
     */
    public record OrderPaidEvent(Long orderId, String number, String paymentMethod, OrderKind kind, Long userId,
                                 String holderName, String email, List<TicketLine> tickets) {
    }

    /** Paiement à la livraison choisi : commande CONFIRMEE (à produire / expédier, encaissement à la livraison). */
    public record OrderConfirmedEvent(Long orderId, String number) {
    }

    /** Commande annulée (expiration de la réservation, annulation admin) : les paiements en cours expirent. */
    public record OrderCancelledEvent(Long orderId, String number, boolean expired) {
    }

    /** Commande remboursée : le paiement confirmé passe REMBOURSE. */
    public record OrderRefundedEvent(Long orderId, String number) {
    }

    /** Commande livrée : un paiement à la livraison est alors encaissé. */
    public record OrderDeliveredEvent(Long orderId, String number) {
    }

    /** Commande expédiée (e-mail de suivi au Sprint 4). */
    public record OrderShippedEvent(Long orderId, String number) {
    }
}
