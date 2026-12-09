package com.notclassic.ordering.application;

import com.notclassic.catalog.application.StockService;
import com.notclassic.events.application.TicketingService;
import com.notclassic.ordering.domain.Order;
import com.notclassic.ordering.domain.OrderItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Effets d'une commande sur le stock et la billetterie (RG-05), appliqués ligne par ligne.
 * Les créations Studio sont produites à la demande : aucun stock à réserver.
 */
@Component
@RequiredArgsConstructor
class InventoryEffects {

    private final StockService stock;
    private final TicketingService ticketing;

    /** Paiement confirmé / commande confirmée : réservations → ventes. */
    void commit(Order order) {
        for (OrderItem i : order.getItems()) {
            if (i.getTicketTierId() != null) {
                ticketing.confirm(i.getTicketTierId(), i.getQuantity());
            }
            if (i.getProductVariantId() != null) {
                stock.commit(i.getProductVariantId(), i.getQuantity(), order.getId());
            }
        }
    }

    /** Expiration ou annulation avant paiement : réservations libérées. */
    void release(Order order) {
        for (OrderItem i : order.getItems()) {
            if (i.getTicketTierId() != null) {
                ticketing.release(i.getTicketTierId(), i.getQuantity());
            }
            if (i.getProductVariantId() != null) {
                stock.release(i.getProductVariantId(), i.getQuantity(), order.getId());
            }
        }
    }

    /** Annulation / remboursement après vente : articles standard réintégrés, billets remis en vente. */
    void restore(Order order, Long adminId) {
        for (OrderItem i : order.getItems()) {
            if (i.getTicketTierId() != null) {
                ticketing.refund(i.getTicketTierId(), i.getQuantity());
            }
            if (i.getProductVariantId() != null) {
                stock.restock(i.getProductVariantId(), i.getQuantity(), order.getId(), adminId);
            }
        }
    }
}
