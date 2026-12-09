package com.notclassic.notification.application;

import com.notclassic.content.application.SettingsService;
import com.notclassic.events.application.TicketService;
import com.notclassic.events.application.TicketService.TicketView;
import com.notclassic.notification.domain.Notification;
import com.notclassic.ordering.application.OrderService.MailView;
import com.notclassic.ordering.api.dto.OrderDtos.OrderItemDto;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.crypto.QrCodes;
import com.notclassic.shipping.application.ShipmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Compose les e-mails (Thymeleaf, templates/mail) dans la langue de la commande. Les images des billets
 * (QR codes) sont jointes en ligne (cid:) : elles s'affichent sans dépendre d'un serveur d'images.
 */
@Component
@RequiredArgsConstructor
class MailComposer {

    private static final ZoneId OUAGA = ZoneId.of("Africa/Ouagadougou");

    private final TemplateEngine templates;
    private final SettingsService settings;
    private final TicketService tickets;
    private final ShipmentService shipments;

    @Value("${notclassic.site-url:http://localhost:5173}")
    private String siteUrl;

    record Inline(String contentId, byte[] png) {
    }

    record Mail(String subject, String html, List<Inline> images) {
    }

    Mail compose(Notification.Type type, MailView order) {
        boolean en = "en".equals(order.locale()) && type != Notification.Type.ADMIN_NEW_ORDER;
        Locale locale = en ? Locale.ENGLISH : Locale.FRENCH;
        Context ctx = new Context(locale);
        ctx.setVariable("en", en);
        ctx.setVariable("number", order.number());
        ctx.setVariable("siteUrl", siteUrl);
        ctx.setVariable("orderUrl", siteUrl + "/commande/" + order.number());
        ctx.setVariable("customer", order.address().getOrDefault("fullName", ""));
        ctx.setVariable("email", order.email());
        ctx.setVariable("phone", order.phone());
        ctx.setVariable("items", order.items().stream().map(i -> item(i, locale)).toList());
        ctx.setVariable("subtotal", money(order.subtotal(), locale));
        ctx.setVariable("shippingFee", order.shippingFee().amount() == 0 ? (en ? "Free" : "Offerte") : money(order.shippingFee(), locale));
        ctx.setVariable("discount", order.discount().amount() == 0 ? null : money(order.discount(), locale));
        ctx.setVariable("total", money(order.total(), locale));
        ctx.setVariable("tickets", order.kind() == com.notclassic.ordering.domain.OrderKind.TICKETS);
        ctx.setVariable("address", String.join(", ", java.util.stream.Stream.of("line1", "line2", "city")
                .map(order.address()::get).filter(Objects::nonNull).toList()));
        ctx.setVariable("shippingMethod", order.shippingMethod());
        ctx.setVariable("whatsappUrl", settings.find(SettingsService.WHATSAPP_INVITE_URL).orElse(null));
        ctx.setVariable("date", format(order.createdAt(), locale));

        List<Inline> images = new ArrayList<>();
        String subject;
        String template;
        switch (type) {
            case PAYMENT_CONFIRMED -> {
                subject = en ? "Order " + order.number() + " confirmed — NOT CLASSIC" : "Commande " + order.number() + " confirmée — NOT CLASSIC";
                ctx.setVariable("cashOnDelivery", false);
                template = "mail/order";
            }
            case ORDER_CREATED -> {
                subject = en ? "Order " + order.number() + " confirmed — pay on delivery" : "Commande " + order.number() + " confirmée — paiement à la livraison";
                ctx.setVariable("cashOnDelivery", true);
                template = "mail/order";
            }
            case TICKETS_RESERVED -> {
                ctx.setVariable("ticketList", ticketViews(order.id(), locale, images));
                ctx.setVariable("transferNumber", settings.find("payment.transfer.number").orElse("+226 64 28 72 23"));
                String digits = settings.find("payment.transfer.number").orElse("+226 64 28 72 23").replaceAll("[^0-9]", "");
                ctx.setVariable("whatsappProofUrl", "https://wa.me/" + digits + "?text=" + java.net.URLEncoder.encode(
                        "Preuve de paiement — commande " + order.number(), java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"));
                ctx.setVariable("reservationHours", settings.find("tickets.reservation.hours").orElse("48"));
                subject = en ? "Reservation " + order.number() + " — pay to confirm your tickets"
                        : "Réservation " + order.number() + " — paie pour valider tes billets";
                template = "mail/tickets-reserved";
            }
            case TICKETS_ISSUED -> {
                List<Map<String, Object>> views = ticketViews(order.id(), locale, images);
                List<TicketView> list = tickets.forOrderWithoutImages(order.id(), locale);
                ctx.setVariable("ticketList", views);
                String event = list.isEmpty() ? "" : list.getFirst().eventTitle();
                subject = en ? "Your tickets — " + event : "Tes billets — " + event;
                template = "mail/tickets";
            }
            case ORDER_SHIPPED -> {
                var s = shipments.find(order.id()).orElse(null);
                ctx.setVariable("carrier", s == null ? null : s.carrier());
                ctx.setVariable("trackingNumber", s == null ? null : s.trackingNumber());
                ctx.setVariable("trackingUrl", s == null ? null : s.trackingUrl());
                subject = en ? "Your order " + order.number() + " is on its way" : "Ta commande " + order.number() + " est en route";
                template = "mail/shipped";
            }
            case ADMIN_NEW_ORDER -> {
                ctx.setVariable("status", order.status());
                ctx.setVariable("adminUrl", siteUrl + "/admin/orders/" + order.id());
                subject = "Nouvelle commande " + order.number() + " — " + money(order.total(), Locale.FRENCH);
                template = "mail/admin-order";
            }
            default -> throw new IllegalArgumentException("No template for " + type);
        }
        return new Mail(subject, templates.process(template, ctx), images);
    }

    private List<Map<String, Object>> ticketViews(Long orderId, Locale locale, List<Inline> images) {
        List<Map<String, Object>> views = new ArrayList<>();
        for (TicketView t : tickets.forOrderWithoutImages(orderId, locale)) {
            String cid = "qr-" + t.code();
            images.add(new Inline(cid, QrCodes.png(t.qrPayload(), 360)));
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("code", t.code());
            v.put("cid", cid);
            v.put("event", t.eventTitle());
            v.put("tier", t.tierName());
            v.put("date", format(t.startsAt(), locale));
            v.put("venue", t.venueName() + ", " + t.city());
            v.put("holder", t.holderName());
            v.put("included", t.includedItem());
            views.add(v);
        }
        return views;
    }

    private Map<String, Object> item(OrderItemDto i, Locale locale) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", i.name());
        m.put("kind", i.kind());
        m.put("detail", String.join(" · ", java.util.stream.Stream.of(i.colorName(), i.sizeLabel() == null ? null
                : (locale == Locale.ENGLISH ? "Size " : "Taille ") + i.sizeLabel(), "× " + i.quantity()).filter(Objects::nonNull).toList()));
        m.put("total", money(i.total(), locale));
        m.put("imageUrl", i.imageUrl() == null ? null : i.imageUrl().startsWith("http") ? i.imageUrl() : siteUrl + i.imageUrl());
        return m;
    }

    static String money(MoneyDto m, Locale locale) {
        NumberFormat f = NumberFormat.getCurrencyInstance(locale == Locale.ENGLISH ? Locale.UK : Locale.FRANCE);
        Currency currency = Currency.getInstance(m.currency());
        f.setCurrency(currency);
        int digits = "XOF".equals(m.currency()) ? 0 : 2;
        f.setMinimumFractionDigits(digits);
        f.setMaximumFractionDigits(digits);
        return f.format(m.amount() / Math.pow(10, digits)).replace(' ', ' ').replace(' ', ' ');
    }

    private static String format(Instant at, Locale locale) {
        return at == null ? "" : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
                .withLocale(locale).withZone(OUAGA).format(at);
    }
}
