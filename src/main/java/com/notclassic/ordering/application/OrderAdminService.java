package com.notclassic.ordering.application;

import com.notclassic.ordering.api.dto.OrderDtos.AdminOrderDetail;
import com.notclassic.ordering.api.dto.OrderDtos.AdminOrderSummary;
import com.notclassic.ordering.api.dto.OrderDtos.ShipmentDto;
import com.notclassic.ordering.api.dto.OrderDtos.ShipmentRequest;
import com.notclassic.ordering.domain.InvalidOrderTransitionException;
import com.notclassic.ordering.domain.Order;
import com.notclassic.ordering.domain.OrderEvents.OrderCancelledEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderDeliveredEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderRefundedEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderShippedEvent;
import com.notclassic.ordering.domain.OrderItem;
import com.notclassic.ordering.domain.OrderStatus;
import com.notclassic.ordering.infrastructure.OrderRepository;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.api.PageResponse;
import com.notclassic.shipping.application.ShipmentService;
import com.notclassic.shipping.application.ShippingService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

/** Suivi des commandes au back-office (EF-39) : recherche, détail, transitions, expédition. */
@Service
@RequiredArgsConstructor
@Transactional
public class OrderAdminService {

    /** Statuts posés par le paiement uniquement, jamais à la main. */
    private static final Set<OrderStatus> PAYMENT_DRIVEN = Set.of(OrderStatus.PAYEE, OrderStatus.CONFIRMEE);

    /** Une commande de billets ne se produit ni ne s'expédie : annulation (avant paiement) ou remboursement. */
    private static final Set<OrderStatus> TICKET_STATES = Set.of(OrderStatus.ANNULEE, OrderStatus.REMBOURSEE);

    private final OrderRepository orders;
    private final InventoryEffects inventory;
    private final ShipmentService shipments;
    private final ShippingService shipping;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderSummary> search(OrderStatus status, String q, Pageable pageable) {
        String query = q == null || q.isBlank() ? null : q.trim();
        return PageResponse.of(orders.search(status, query, pageable), o -> new AdminOrderSummary(o.getId(),
                o.getNumber(), o.getKind().name(), o.getStatus().name(), o.getCreatedAt(), o.getShippingAddress().get("fullName"), o.getEmail(),
                o.shippingCity(), MoneyDto.from(o.total()), o.getItems().stream().mapToInt(OrderItem::getQuantity).sum()));
    }

    @Transactional(readOnly = true)
    public AdminOrderDetail detail(Long id) {
        return toDetail(load(id));
    }

    /** Transition manuelle (production, expédition, livraison, annulation, remboursement) et ses effets de stock. */
    public AdminOrderDetail changeStatus(Long id, String rawStatus, String note) {
        OrderStatus target;
        try {
            target = OrderStatus.valueOf(rawStatus);
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("order.unknown-status", "Unknown order status " + rawStatus + ".");
        }
        if (PAYMENT_DRIVEN.contains(target)) {
            throw ApiException.unprocessable("order.payment-driven-status", target + " is set by the payment, not manually.");
        }
        Order o = orders.findForUpdate(id).orElseThrow(OrderService::notFound);
        if (o.isTicketOrder() && !TICKET_STATES.contains(target)) {
            throw ApiException.conflict("order.invalid-transition", "A ticket order cannot be " + target + ".");
        }
        OrderStatus from = o.getStatus();
        Instant now = clock.instant();
        try {
            o.transitionTo(target, now);
        } catch (InvalidOrderTransitionException e) {
            throw ApiException.conflict("order.invalid-transition", e.getMessage() + ".");
        }
        switch (target) {
            case ANNULEE -> {
                if (from == OrderStatus.EN_ATTENTE_PAIEMENT) {
                    inventory.release(o);
                } else {
                    inventory.restore(o, CurrentUser.idOrNull()); // à la livraison : le stock avait été vendu
                }
                events.publishEvent(new OrderCancelledEvent(o.getId(), o.getNumber(), false));
            }
            case REMBOURSEE -> {
                inventory.restore(o, CurrentUser.idOrNull());
                events.publishEvent(new OrderRefundedEvent(o.getId(), o.getNumber()));
            }
            case EXPEDIEE -> {
                shipments.markShipped(o.getId(), now);
                events.publishEvent(new OrderShippedEvent(o.getId(), o.getNumber()));
            }
            case LIVREE -> {
                shipments.markDelivered(o.getId(), now);
                events.publishEvent(new OrderDeliveredEvent(o.getId(), o.getNumber()));
            }
            default -> {
            }
        }
        if (note != null && !note.isBlank()) {
            String line = "[" + now + "] " + from + " → " + target + " : " + note.trim();
            o.setNotes(o.getNotes() == null ? line : o.getNotes() + "\n" + line);
        }
        return toDetail(o);
    }

    public AdminOrderDetail updateShipment(Long id, ShipmentRequest req) {
        Order o = load(id);
        shipments.update(o.getId(), req.carrier(), req.trackingNumber(), req.trackingUrl());
        return toDetail(o);
    }

    private Order load(Long id) {
        return orders.findById(id).orElseThrow(OrderService::notFound);
    }

    private AdminOrderDetail toDetail(Order o) {
        ShipmentDto shipment = shipments.find(o.getId()).map(s -> new ShipmentDto(s.carrier(), s.trackingNumber(),
                s.trackingUrl(), s.status(), s.shippedAt(), s.deliveredAt())).orElse(null);
        return new AdminOrderDetail(o.getId(), o.getNumber(), o.getKind().name(), o.getStatus().name(),
                o.getStatus().nextStates().stream().filter(s -> !PAYMENT_DRIVEN.contains(s))
                        .filter(s -> !o.isTicketOrder() || TICKET_STATES.contains(s))
                        .sorted(Comparator.comparingInt(Enum::ordinal)).map(Enum::name).toList(),
                o.getCreatedAt(), o.getUpdatedAt(), o.getUserId(), o.getEmail(), o.getPhone(), o.getLocale(),
                o.getShippingAddress(), o.getShippingMethodId() == null ? null
                        : shipping.methodName(o.getShippingMethodId(), Locale.FRENCH).orElse(null),
                null, OrderService.items(o), MoneyDto.from(o.subtotal()), MoneyDto.from(o.shippingFee()),
                MoneyDto.from(o.discount()), MoneyDto.from(o.total()), o.getPaidAt(), o.getCancelledAt(),
                o.getReservationExpiresAt(), o.getNotes(), shipment);
    }
}
