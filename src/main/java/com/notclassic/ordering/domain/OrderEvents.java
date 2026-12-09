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
     * Paiement reçu (validé par l'admin) : commande PAYEE. Pour une commande de billets, les billets réservés
     * deviennent valables à l'entrée (ou sont émis s'ils ne l'étaient pas encore).
     */
    public record OrderPaidEvent(Long orderId, String number, String paymentMethod, OrderKind kind, Long userId,
                                 String holderName, String email, List<TicketLine> tickets) {
    }

    /**
     * Paiement différé choisi (à la livraison, ou transfert Mobile Money pour des billets) : commande CONFIRMEE,
     * stock / places retenus. Pour des billets : réservation (QR de réservation, pas encore valable à l'entrée).
     */
    public record OrderConfirmedEvent(Long orderId, String number, OrderKind kind, Long userId, String holderName,
                                      String email, List<TicketLine> tickets) {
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
