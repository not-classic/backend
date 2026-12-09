package com.notclassic.ordering.application;

import com.notclassic.content.application.SettingsService;
import com.notclassic.ordering.api.dto.OrderDtos.CreateOrderRequest;
import com.notclassic.ordering.api.dto.OrderDtos.CreatedOrder;
import com.notclassic.ordering.api.dto.OrderDtos.LineRequest;
import com.notclassic.ordering.api.dto.OrderDtos.OrderDetailDto;
import com.notclassic.ordering.api.dto.OrderDtos.OrderItemDto;
import com.notclassic.ordering.api.dto.OrderDtos.OrderSummaryDto;
import com.notclassic.ordering.api.dto.OrderDtos.PromoDto;
import com.notclassic.ordering.api.dto.OrderDtos.QuoteLine;
import com.notclassic.ordering.api.dto.OrderDtos.QuoteRequest;
import com.notclassic.ordering.api.dto.OrderDtos.QuoteResponse;
import com.notclassic.ordering.api.dto.OrderDtos.ShippingOptionDto;
import com.notclassic.ordering.api.dto.OrderDtos.TicketOrderRequest;
import com.notclassic.ordering.api.dto.OrderDtos.TicketQuoteRequest;
import com.notclassic.ordering.domain.OrderEvents.TicketLine;
import com.notclassic.ordering.domain.OrderKind;
import com.notclassic.ordering.domain.InvalidOrderTransitionException;
import com.notclassic.ordering.domain.Order;
import com.notclassic.ordering.domain.OrderEvents.OrderCancelledEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderConfirmedEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderPaidEvent;
import com.notclassic.ordering.domain.OrderItem;
import com.notclassic.ordering.domain.OrderStatus;
import com.notclassic.ordering.infrastructure.OrderRepository;
import com.notclassic.promotion.application.PromotionService;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.crypto.TokenGenerator;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Money;
import com.notclassic.shipping.application.ShippingService;
import com.notclassic.shipping.application.ShippingService.ShippingOption;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Checkout et commande (UC9-UC10) : devis, création avec réservation 15 min, accès invité par jeton,
 * et API publique pour le module payment (commande payable, paiement confirmé, paiement à la livraison).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class OrderService {

    private final OrderRepository orders;
    private final LinePricer pricer;
    private final InventoryEffects inventory;
    private final ShippingService shipping;
    private final PromotionService promotions;
    private final CheckoutPolicy policy;
    private final SettingsService settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    // ---------- Devis ----------

    /** Prix recalculés, livraison selon l'adresse, code promo, moyens de paiement : rien n'est réservé. */
    @Transactional(readOnly = true)
    public QuoteResponse quote(QuoteRequest req, Locale locale) {
        requireKind(req.lines(), OrderKind.MERCHANDISE);
        CurrencyCode currency = policy.currencyFor(req.country());
        CurrencyConverter fx = policy.converter();
        List<QuoteLine> lines = new ArrayList<>();
        Money subtotal = Money.zero(currency);
        boolean orderable = true;
        for (int i = 0; i < req.lines().size(); i++) {
            LineRequest line = req.lines().get(i);
            LinePricer.Priced p = pricer.quote(line, currency, fx, locale);
            orderable &= p.issue() == null;
            subtotal = subtotal.plus(p.total());
            lines.add(new QuoteLine(i, p.kind().name(), p.name(), p.detail(), p.imageUrl(), MoneyDto.from(p.unitPrice()),
                    p.quantity(), MoneyDto.from(p.total()), p.issue() == null, p.issue(), p.maxQuantity()));
        }
        List<ShippingOption> options = shipping.options(req.country(), req.city(), subtotal, fx, locale);
        ShippingOption selected = options.stream().filter(o -> o.id().equals(req.shippingMethodId())).findFirst()
                .orElse(options.isEmpty() ? null : options.getFirst());
        PromoDto promo = null;
        Money discount = Money.zero(currency);
        if (req.promoCode() != null && !req.promoCode().isBlank()) {
            PromotionService.Evaluation e = promotions.evaluate(req.promoCode(), subtotal, fx);
            promo = new PromoDto(e.code(), e.valid(), e.rejection(), MoneyDto.from(e.discount()));
            discount = e.discount();
        }
        Money shippingFee = selected == null ? Money.zero(currency) : selected.fee();
        List<String> methods = selected == null ? List.of()
                : policy.paymentMethods(req.country(), req.city(), selected.cashOnDelivery());
        return new QuoteResponse(currency.name(), lines, MoneyDto.from(subtotal),
                options.stream().map(OrderService::toDto).toList(), selected == null ? null : selected.id(),
                MoneyDto.from(shippingFee), promo, MoneyDto.from(discount),
                MoneyDto.from(subtotal.plus(shippingFee).minus(discount)), methods, orderable && selected != null);
    }

    // ---------- Création ----------

    public CreatedOrder create(CreateOrderRequest req, Locale requestLocale) {
        requireKind(req.lines(), OrderKind.MERCHANDISE);
        Locale locale = req.locale() != null ? Locale.forLanguageTag(req.locale()) : requestLocale;
        String country = req.address().country();
        String city = req.address().city().trim();
        CurrencyCode currency = policy.currencyFor(country);
        CurrencyConverter fx = policy.converter();

        // Réservations (verrous ligne) : la moindre indisponibilité annule la transaction, donc toutes les réservations
        List<OrderItem> items = req.lines().stream().map(l -> pricer.reserve(l, currency, fx, locale)).toList();
        Money subtotal = items.stream().map(OrderItem::lineTotal).reduce(Money::plus).orElseThrow();
        ShippingOption method = shipping.choose(req.shippingMethodId(), country, city, subtotal, fx, locale);
        PromotionService.Evaluation promo = req.promoCode() == null || req.promoCode().isBlank() ? null
                : promotions.require(req.promoCode(), subtotal, fx);

        Instant now = clock.instant();
        String token = TokenGenerator.newToken();
        Order order = Order.create(new Order.Draft(OrderKind.MERCHANDISE, CurrentUser.idOrNull(), req.email().trim().toLowerCase(Locale.ROOT),
                req.phone().replace(" ", ""), locale.getLanguage().equals("en") ? "en" : "fr", address(req), country,
                method.id(), promo == null ? null : promo.promoCodeId(), method.fee(),
                promo == null ? null : promo.discount(), now.plus(policy.reservationDuration())), items,
                TokenGenerator.sha256Hex(token), now);
        order.setNotes(req.notes() == null || req.notes().isBlank() ? null : req.notes().trim());
        while (orders.existsByNumber(order.getNumber())) {
            order.renumber(now);
        }
        orders.saveAndFlush(order);
        log.info("Order {} created: {} {} ({} lines)", order.getNumber(), order.getTotalMinor(), order.getCurrency(), items.size());
        return new CreatedOrder(order.getNumber(), token, order.getStatus().name(), MoneyDto.from(order.total()),
                order.getReservationExpiresAt(), policy.paymentMethods(country, city, method.cashOnDelivery()));
    }

    // ---------- Billets : parcours séparé, sans adresse ni livraison ----------

    @Transactional(readOnly = true)
    public QuoteResponse quoteTickets(TicketQuoteRequest req, Locale locale) {
        requireKind(req.lines(), OrderKind.TICKETS);
        CurrencyCode currency = policy.currencyFor(req.country());
        CurrencyConverter fx = policy.converter();
        List<QuoteLine> lines = new ArrayList<>();
        Money subtotal = Money.zero(currency);
        boolean orderable = true;
        for (int i = 0; i < req.lines().size(); i++) {
            LinePricer.Priced p = pricer.quote(req.lines().get(i), currency, fx, locale);
            orderable &= p.issue() == null;
            subtotal = subtotal.plus(p.total());
            lines.add(new QuoteLine(i, p.kind().name(), p.name(), p.detail(), p.imageUrl(), MoneyDto.from(p.unitPrice()),
                    p.quantity(), MoneyDto.from(p.total()), p.issue() == null, p.issue(), p.maxQuantity()));
        }
        PromoDto promo = null;
        Money discount = Money.zero(currency);
        if (req.promoCode() != null && !req.promoCode().isBlank()) {
            PromotionService.Evaluation e = promotions.evaluate(req.promoCode(), subtotal, fx);
            promo = new PromoDto(e.code(), e.valid(), e.rejection(), MoneyDto.from(e.discount()));
            discount = e.discount();
        }
        return new QuoteResponse(currency.name(), lines, MoneyDto.from(subtotal), List.of(), null,
                MoneyDto.from(Money.zero(currency)), promo, MoneyDto.from(discount),
                MoneyDto.from(subtotal.minus(discount)), policy.ticketPaymentMethods(), orderable);
    }

    public CreatedOrder createTicketOrder(TicketOrderRequest req, Locale requestLocale) {
        requireKind(req.lines(), OrderKind.TICKETS);
        Locale locale = req.locale() != null ? Locale.forLanguageTag(req.locale()) : requestLocale;
        CurrencyCode currency = policy.currencyFor(req.country());
        CurrencyConverter fx = policy.converter();
        List<OrderItem> items = req.lines().stream().map(l -> pricer.reserve(l, currency, fx, locale)).toList();
        Money subtotal = items.stream().map(OrderItem::lineTotal).reduce(Money::plus).orElseThrow();
        PromotionService.Evaluation promo = req.promoCode() == null || req.promoCode().isBlank() ? null
                : promotions.require(req.promoCode(), subtotal, fx);
        Instant now = clock.instant();
        String token = TokenGenerator.newToken();
        Map<String, String> buyer = new LinkedHashMap<>();
        buyer.put("fullName", req.fullName().trim());
        buyer.put("country", req.country());
        Order order = Order.create(new Order.Draft(OrderKind.TICKETS, CurrentUser.idOrNull(),
                req.email().trim().toLowerCase(Locale.ROOT), req.phone().replace(" ", ""),
                locale.getLanguage().equals("en") ? "en" : "fr", buyer, req.country(), null,
                promo == null ? null : promo.promoCodeId(), Money.zero(currency), promo == null ? null : promo.discount(),
                now.plus(policy.reservationDuration())), items, TokenGenerator.sha256Hex(token), now);
        while (orders.existsByNumber(order.getNumber())) {
            order.renumber(now);
        }
        orders.saveAndFlush(order);
        log.info("Ticket order {} created: {} {}", order.getNumber(), order.getTotalMinor(), order.getCurrency());
        return new CreatedOrder(order.getNumber(), token, order.getStatus().name(), MoneyDto.from(order.total()),
                order.getReservationExpiresAt(), paymentMethods(order));
    }

    /** Articles et billets sont commandés séparément (parcours, paiement et suivi différents). */
    private static void requireKind(List<LineRequest> lines, OrderKind kind) {
        boolean tickets = lines.stream().map(LinePricer::kindOf).allMatch(k -> k == OrderItem.Kind.TICKET);
        boolean anyTicket = lines.stream().map(LinePricer::kindOf).anyMatch(k -> k == OrderItem.Kind.TICKET);
        if (kind == OrderKind.TICKETS ? !tickets : anyTicket) {
            throw ApiException.unprocessable("order.tickets-separate", kind == OrderKind.TICKETS
                    ? "Only tickets can be ordered here." : "Tickets are ordered separately from items.");
        }
    }

    private static Map<String, String> address(CreateOrderRequest req) {
        var a = req.address();
        Map<String, String> m = new LinkedHashMap<>();
        m.put("fullName", a.fullName().trim());
        m.put("line1", a.line1().trim());
        if (a.line2() != null && !a.line2().isBlank()) {
            m.put("line2", a.line2().trim());
        }
        m.put("city", a.city().trim());
        if (a.region() != null && !a.region().isBlank()) {
            m.put("region", a.region().trim());
        }
        if (a.postalCode() != null && !a.postalCode().isBlank()) {
            m.put("postalCode", a.postalCode().trim());
        }
        m.put("country", a.country());
        return m;
    }

    // ---------- Accès (invité par jeton, ou client propriétaire) ----------

    /** Commande introuvable ou jeton invalide : même réponse 404, pour ne pas révéler l'existence d'un numéro. */
    @Transactional(readOnly = true)
    public Order requireAccess(String number, String token) {
        Order o = orders.findByNumber(number).orElseThrow(OrderService::notFound);
        boolean tokenOk = token != null && !token.isBlank() && MessageDigest.isEqual(
                TokenGenerator.sha256Hex(token).getBytes(StandardCharsets.US_ASCII),
                o.getAccessTokenHash().getBytes(StandardCharsets.US_ASCII));
        Long userId = CurrentUser.idOrNull();
        if (!tokenOk && (userId == null || !userId.equals(o.getUserId()))) {
            throw notFound();
        }
        return o;
    }

    @Transactional(readOnly = true)
    public OrderDetailDto detail(String number, String token, Locale locale) {
        Order o = requireAccess(number, token);
        String whatsapp = o.getStatus().isPlaced() ? settings.find(SettingsService.WHATSAPP_INVITE_URL).orElse(null) : null;
        return new OrderDetailDto(o.getNumber(), o.getKind().name(), o.getStatus().name(), o.getCreatedAt(), o.getEmail(),
                o.getPhone(), o.getShippingAddress(), methodName(o, locale),
                items(o), MoneyDto.from(o.subtotal()), MoneyDto.from(o.shippingFee()), MoneyDto.from(o.discount()),
                MoneyDto.from(o.total()), o.getPaidAt(), o.getReservationExpiresAt(), paymentMethods(o), whatsapp,
                transferInstructions(o));
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryDto> mine(Long userId) {
        return orders.findAllByUserIdOrderByCreatedAtDesc(userId).stream().map(o -> new OrderSummaryDto(o.getNumber(),
                o.getKind().name(), o.getStatus().name(), o.getCreatedAt(), MoneyDto.from(o.total()),
                o.getItems().stream().mapToInt(OrderItem::getQuantity).sum(),
                o.getItems().isEmpty() ? null : o.getItems().getFirst().getImageUrl())).toList();
    }

    String methodName(Order o, Locale locale) {
        return o.getShippingMethodId() == null ? null : shipping.methodName(o.getShippingMethodId(), locale).orElse(null);
    }

    /** Vue d'une commande pour les e-mails (module notification). */
    @Transactional(readOnly = true)
    public java.util.Optional<MailView> mailView(Long orderId) {
        return orders.findById(orderId).map(o -> {
            Locale locale = Locale.forLanguageTag(o.getLocale());
            return new MailView(o.getId(), o.getNumber(), o.getKind(), o.getStatus().name(), o.getEmail(), o.getPhone(),
                    o.getLocale(), o.getShippingAddress(), methodName(o, locale), items(o), MoneyDto.from(o.subtotal()),
                    MoneyDto.from(o.shippingFee()), MoneyDto.from(o.discount()), MoneyDto.from(o.total()), o.getCreatedAt());
        });
    }

    public record MailView(Long id, String number, OrderKind kind, String status, String email, String phone,
                           String locale, Map<String, String> address, String shippingMethod, List<OrderItemDto> items,
                           MoneyDto subtotal, MoneyDto shippingFee, MoneyDto discount, MoneyDto total, Instant createdAt) {
    }

    static List<OrderItemDto> items(Order o) {
        return o.getItems().stream().map(i -> new OrderItemDto(i.kind().name(), i.getProductName(),
                "-".equals(i.getSizeLabel()) ? null : i.getSizeLabel(), "-".equals(i.getColorName()) ? null : i.getColorName(),
                i.getQuantity(), MoneyDto.from(i.unitPrice()), MoneyDto.from(i.lineTotal()), i.getImageUrl(), null)).toList();
    }

    // ---------- API publique pour le module payment ----------

    /** Ce dont le paiement a besoin : montant, statut, moyens autorisés pour cette adresse et ce mode de livraison. */
    public record PayableOrder(Long id, String number, OrderStatus status, Money total, String email, String locale,
                               List<String> allowedMethods, Instant reservationExpiresAt, String customerName,
                               String phone) {

        public boolean awaitingPayment() {
            return status == OrderStatus.EN_ATTENTE_PAIEMENT;
        }
    }

    @Transactional(readOnly = true)
    public PayableOrder payable(String number, String token) {
        return toPayable(requireAccess(number, token));
    }

    @Transactional(readOnly = true)
    public PayableOrder payable(Long orderId) {
        return toPayable(orders.findById(orderId).orElseThrow(OrderService::notFound));
    }

    private PayableOrder toPayable(Order o) {
        return new PayableOrder(o.getId(), o.getNumber(), o.getStatus(), o.total(), o.getEmail(), o.getLocale(),
                paymentMethods(o), o.getReservationExpiresAt(), o.getShippingAddress().get("fullName"), o.getPhone());
    }

    private List<String> paymentMethods(Order o) {
        if (o.isTicketOrder()) {
            return policy.ticketPaymentMethods(); // transfert Mobile Money, validé à la main
        }
        boolean cod = shipping.options(o.getShippingCountry(), o.shippingCity(), o.subtotal(), policy.converter(), Locale.FRENCH)
                .stream().anyMatch(m -> m.id().equals(o.getShippingMethodId()) && m.cashOnDelivery());
        return policy.paymentMethods(o.getShippingCountry(), o.shippingCity(), cod);
    }

    /**
     * Paiement différé choisi (à la livraison pour des articles, transfert Mobile Money pour des billets) :
     * commande ferme (stock et places vendus), encaissement validé plus tard par l'admin.
     * Billets : réservation — QR de réservation, valable à l'entrée une fois le paiement validé.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void confirmDeferredPayment(Long orderId) {
        Order o = orders.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        transition(o, OrderStatus.CONFIRMEE);
        inventory.commit(o);
        if (o.getPromoCodeId() != null) {
            promotions.recordUse(o.getPromoCodeId());
        }
        events.publishEvent(new OrderConfirmedEvent(o.getId(), o.getNumber(), o.getKind(), o.getUserId(),
                o.getShippingAddress().get("fullName"), o.getEmail(), ticketLines(o)));
        log.info("Order {} confirmed ({})", o.getNumber(), o.isTicketOrder() ? "ticket reservation" : "cash on delivery");
    }

    /**
     * Encaissement validé par l'admin (paiement à la livraison reçu, transfert Mobile Money reçu) :
     * CONFIRMEE → PAYEE ; après une étape de livraison, la date de paiement est seulement notée.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markPaymentReceived(Long orderId, String paymentMethod) {
        Order o = orders.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        switch (o.getStatus()) {
            case CONFIRMEE -> o.transitionTo(OrderStatus.PAYEE, clock.instant());
            case EN_PRODUCTION, PRETE, EXPEDIEE, LIVREE -> o.recordPayment(clock.instant());
            default -> throw ApiException.conflict("order.not-awaiting-payment",
                    "This order is not awaiting a payment (" + o.getStatus() + ").");
        }
        events.publishEvent(new OrderPaidEvent(o.getId(), o.getNumber(), paymentMethod, o.getKind(), o.getUserId(),
                o.getShippingAddress().get("fullName"), o.getEmail(), ticketLines(o)));
        log.info("Order {}: payment received ({})", o.getNumber(), paymentMethod);
    }

    private static List<TicketLine> ticketLines(Order o) {
        return o.getItems().stream().filter(i -> i.getTicketTierId() != null)
                .map(i -> new TicketLine(i.getId(), i.getTicketTierId(), i.getProductVariantId(), i.getQuantity())).toList();
    }

    /** Instructions de paiement d'une réservation de billets non payée (numéro, WhatsApp, échéance). */
    public record TransferInstructions(String number, String whatsappUrl, Instant deadline) {
    }

    TransferInstructions transferInstructions(Order o) {
        if (!o.isTicketOrder() || o.getStatus() != OrderStatus.CONFIRMEE || o.getPaidAt() != null) {
            return null;
        }
        String number = policy.transferNumber();
        String digits = number.replaceAll("[^0-9]", "");
        String text = java.net.URLEncoder.encode("Preuve de paiement — commande " + o.getNumber() + " ("
                + o.total().amount() + " F CFA)", java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        return new TransferInstructions(number, "https://wa.me/" + digits + "?text=" + text,
                o.getCreatedAt() == null ? null : o.getCreatedAt().plus(policy.ticketReservationDuration()));
    }

    // ---------- Expiration (RG-05) ----------

    @Transactional(readOnly = true)
    public List<Long> expiredReservations() {
        return orders.findExpiredReservations(OrderStatus.EN_ATTENTE_PAIEMENT, clock.instant());
    }

    /** Annule une commande dont la réservation a expiré (idempotent, verrou ligne). */
    public boolean expire(Long orderId) {
        Order o = orders.findForUpdate(orderId).orElse(null);
        if (o == null || !o.isReservationExpired(clock.instant())) {
            return false;
        }
        o.transitionTo(OrderStatus.ANNULEE, clock.instant());
        inventory.release(o);
        events.publishEvent(new OrderCancelledEvent(o.getId(), o.getNumber(), true));
        log.info("Order {} expired: reservations released", o.getNumber());
        return true;
    }

    /** Réservations de billets non payées dans le délai (tickets.reservation.hours). */
    @Transactional(readOnly = true)
    public List<Long> unpaidTicketReservations() {
        return orders.findUnpaidTicketReservations(clock.instant().minus(policy.ticketReservationDuration()));
    }

    /** Annule une réservation de billets non payée : places et article inclus libérés, billets annulés. */
    public boolean expireTicketReservation(Long orderId) {
        Order o = orders.findForUpdate(orderId).orElse(null);
        if (o == null || !o.isTicketOrder() || o.getStatus() != OrderStatus.CONFIRMEE || o.getPaidAt() != null
                || o.getCreatedAt().plus(policy.ticketReservationDuration()).isAfter(clock.instant())) {
            return false;
        }
        o.transitionTo(OrderStatus.ANNULEE, clock.instant());
        inventory.restore(o, null);
        events.publishEvent(new OrderCancelledEvent(o.getId(), o.getNumber(), true));
        log.info("Ticket reservation {} expired unpaid: seats released", o.getNumber());
        return true;
    }

    private void transition(Order o, OrderStatus target) {
        try {
            o.transitionTo(target, clock.instant());
        } catch (InvalidOrderTransitionException e) {
            throw ApiException.conflict("order.invalid-transition", e.getMessage() + ".");
        }
    }

    static ApiException notFound() {
        return ApiException.notFound("order.not-found", "Order not found.");
    }

    private static ShippingOptionDto toDto(ShippingOption o) {
        return new ShippingOptionDto(o.id(), o.code(), o.name(), o.zoneName(), MoneyDto.from(o.fee()),
                MoneyDto.from(o.freeAbove()), o.free(), o.minDays(), o.maxDays(), o.cashOnDelivery());
    }
}
