package com.notclassic.ordering.api;

import com.notclassic.ordering.api.dto.OrderDtos.AdminOrderDetail;
import com.notclassic.ordering.api.dto.OrderDtos.AdminOrderSummary;
import com.notclassic.ordering.api.dto.OrderDtos.CreateOrderRequest;
import com.notclassic.ordering.api.dto.OrderDtos.CreatedOrder;
import com.notclassic.ordering.api.dto.OrderDtos.OrderDetailDto;
import com.notclassic.ordering.api.dto.OrderDtos.OrderSummaryDto;
import com.notclassic.ordering.api.dto.OrderDtos.QuoteRequest;
import com.notclassic.ordering.api.dto.OrderDtos.QuoteResponse;
import com.notclassic.ordering.api.dto.OrderDtos.ShipmentRequest;
import com.notclassic.ordering.api.dto.OrderDtos.StatusChangeRequest;
import com.notclassic.ordering.application.OrderAdminService;
import com.notclassic.ordering.application.OrderService;
import com.notclassic.ordering.domain.OrderStatus;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.PageResponse;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Checkout et commandes. Le jeton commande (invité) circule dans l'en-tête {@value #TOKEN_HEADER},
 * jamais dans l'URL (il finirait dans les journaux et l'historique).
 */
@Tag(name = "Orders")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class OrderController {

    public static final String TOKEN_HEADER = "X-Order-Token";

    private final OrderService orders;
    private final OrderAdminService admin;

    @Operation(summary = "Server-side prices, shipping options and fees for the address, promo code, payment methods")
    @PostMapping("/checkout/quote")
    public QuoteResponse quote(@Valid @RequestBody QuoteRequest request) {
        return orders.quote(request, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Create the order: reserves stock and tickets for 15 minutes; returns the order access token once")
    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedOrder create(@Valid @RequestBody CreateOrderRequest request) {
        return orders.create(request, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Tickets checkout: server-side prices, promo code and payment methods (no delivery)")
    @PostMapping("/checkout/tickets/quote")
    public QuoteResponse quoteTickets(@Valid @RequestBody com.notclassic.ordering.api.dto.OrderDtos.TicketQuoteRequest request) {
        return orders.quoteTickets(request, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Create a ticket order (tickets are issued with a signed QR code once paid)")
    @PostMapping("/orders/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedOrder createTicketOrder(@Valid @RequestBody com.notclassic.ordering.api.dto.OrderDtos.TicketOrderRequest request) {
        return orders.createTicketOrder(request, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Order recap (guest token or owner) with the WhatsApp community link once placed")
    @GetMapping("/orders/{number}/confirmation")
    public OrderDetailDto confirmation(@PathVariable String number,
                                       @RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return orders.detail(number, token, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "My orders")
    @GetMapping("/me/orders")
    public List<OrderSummaryDto> mine() {
        return orders.mine(CurrentUser.idOrNull());
    }

    // ---------- Back-office ----------

    @Tag(name = "Admin — Orders")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @GetMapping("/admin/orders")
    public PageResponse<AdminOrderSummary> search(@RequestParam(required = false) OrderStatus status,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "25") int size) {
        return admin.search(status, q, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100)));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @GetMapping("/admin/orders/{id}")
    public AdminOrderDetail detail(@PathVariable Long id) {
        return admin.detail(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @PatchMapping("/admin/orders/{id}/status")
    public AdminOrderDetail changeStatus(@PathVariable Long id, @Valid @RequestBody StatusChangeRequest request) {
        return admin.changeStatus(id, request.status(), request.note());
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @PutMapping("/admin/orders/{id}/shipment")
    public AdminOrderDetail shipment(@PathVariable Long id, @Valid @RequestBody ShipmentRequest request) {
        return admin.updateShipment(id, request);
    }
}
