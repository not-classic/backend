package com.notclassic.events.api;

import com.notclassic.events.application.TicketService;
import com.notclassic.events.application.TicketService.TicketView;
import com.notclassic.events.application.TicketService.Verification;
import com.notclassic.ordering.api.OrderController;
import com.notclassic.ordering.application.OrderService;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Billets : consultation par l'acheteur (jeton commande ou compte) et contrôle à l'entrée (back-office). */
@Tag(name = "Tickets")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService tickets;
    private final OrderService orders;

    public record VerifyRequest(@NotBlank @Size(max = 200) String input) {
    }

    @Operation(summary = "Tickets of an order, with their signed QR codes (guest token or owner)")
    @GetMapping("/orders/{number}/tickets")
    public List<TicketView> forOrder(@PathVariable String number,
                                     @RequestHeader(value = OrderController.TOKEN_HEADER, required = false) String token) {
        return tickets.forOrder(orders.requireAccess(number, token).getId(), LocaleContextHolder.getLocale());
    }

    @Operation(summary = "My tickets")
    @GetMapping("/me/tickets")
    public List<TicketView> mine() {
        return tickets.forUser(CurrentUser.idOrNull(), LocaleContextHolder.getLocale());
    }

    // ---------- Contrôle à l'entrée ----------

    @Tag(name = "Admin — Tickets")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Check a ticket's authenticity from its identifier or the content of its QR code")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @PostMapping("/admin/tickets/verify")
    public Verification verify(@Valid @RequestBody VerifyRequest request) {
        return tickets.verify(request.input());
    }

    @Operation(summary = "Admit the ticket holder (a ticket is valid once)")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @PostMapping("/admin/tickets/check-in")
    public Verification checkIn(@Valid @RequestBody VerifyRequest request) {
        return tickets.checkIn(request.input());
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @GetMapping("/admin/events/{eventId}/tickets")
    public List<TicketView> forEvent(@PathVariable Long eventId) {
        return tickets.forEvent(eventId);
    }
}
