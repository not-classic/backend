package com.notclassic.events.application;

import com.notclassic.catalog.application.StockService;
import com.notclassic.events.domain.Ticket;
import com.notclassic.events.domain.TicketTier;
import com.notclassic.events.infrastructure.TicketRepository;
import com.notclassic.events.infrastructure.TicketTierRepository;
import com.notclassic.ordering.domain.OrderEvents.OrderPaidEvent;
import com.notclassic.ordering.domain.OrderEvents.OrderRefundedEvent;
import com.notclassic.ordering.domain.OrderEvents.TicketLine;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.crypto.QrCodes;
import com.notclassic.shared.domain.LocalizedText;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Billets nominatifs : émission au paiement confirmé (même transaction que le paiement), consultation par
 * l'acheteur, contrôle à l'entrée (identifiant saisi ou QR code signé), annulation au remboursement.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class TicketService {

    private static final int QR_SIZE = 360;

    private final TicketRepository tickets;
    private final TicketTierRepository tiers;
    private final StockService stock;
    private final TicketSigner signer;
    private final Clock clock;

    /** Billet tel que vu par son titulaire (QR code inclus). */
    public record TicketView(String code, String qrPayload, String qrImage, String status, String eventSlug,
                             String eventTitle, String venueName, String city, Instant startsAt, Instant endsAt,
                             String coverImageUrl, String tierName, String holderName, String includedItem,
                             Long orderId, Instant checkedInAt) {
    }

    /** Résultat d'un contrôle : VALID (entrée possible), ALREADY_USED, CANCELLED, FORGED (QR falsifié), UNKNOWN. */
    public record Verification(String result, boolean signedQr, TicketView ticket, boolean eventPast) {
    }

    // ---------- Émission ----------

    /** Paiement confirmé d'une commande de billets : un billet par place, titulaire = acheteur. Idempotent. */
    @EventListener
    public void onOrderPaid(OrderPaidEvent event) {
        for (TicketLine line : event.tickets()) {
            if (tickets.existsByOrderItemId(line.orderItemId())) {
                continue;
            }
            TicketTier tier = tiers.findById(line.tierId()).orElseThrow();
            String included = line.includedVariantId() == null ? null
                    : stock.describe(line.includedVariantId(), Locale.FRENCH)
                    .map(v -> v.productName() + " · " + v.sizeLabel()).orElse(null);
            for (int i = 0; i < line.quantity(); i++) {
                Ticket t = new Ticket(event.orderId(), line.orderItemId(), tier, event.userId(),
                        event.holderName() == null ? event.email() : event.holderName(), event.email(),
                        line.includedVariantId(), included);
                while (tickets.existsByCode(t.getCode())) {
                    t.recode();
                }
                tickets.save(t);
            }
            log.info("Order {}: {} ticket(s) issued for tier {}", event.number(), line.quantity(), line.tierId());
        }
    }

    @EventListener
    public void onOrderRefunded(OrderRefundedEvent event) {
        tickets.findAllByOrderIdOrderByIdAsc(event.orderId()).forEach(Ticket::cancel);
    }

    // ---------- Consultation ----------

    @Transactional(readOnly = true)
    public List<TicketView> forOrder(Long orderId, Locale locale) {
        return tickets.findAllByOrderIdOrderByIdAsc(orderId).stream().map(t -> view(t, locale, true)).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketView> forUser(Long userId, Locale locale) {
        return tickets.findAllByUserIdOrderByCreatedAtDesc(userId).stream().map(t -> view(t, locale, true)).toList();
    }

    /** Pour les e-mails : codes et contenu des QR codes (les images sont jointes en ligne par le module notification). */
    @Transactional(readOnly = true)
    public List<TicketView> forOrderWithoutImages(Long orderId, Locale locale) {
        return tickets.findAllByOrderIdOrderByIdAsc(orderId).stream().map(t -> view(t, locale, false)).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketView> forEvent(Long eventId) {
        return tickets.findAllByEventIdOrderByCreatedAtDesc(eventId).stream().map(t -> view(t, Locale.FRENCH, false)).toList();
    }

    // ---------- Contrôle à l'entrée (back-office) ----------

    @Transactional(readOnly = true)
    public Verification verify(String input) {
        var parsed = signer.parse(input).orElse(null);
        if (parsed == null) {
            return new Verification("UNKNOWN", false, null, false);
        }
        if (parsed.signed() && !parsed.authentic()) {
            log.warn("Forged ticket QR code presented for {}", parsed.code());
            return new Verification("FORGED", true, null, false);
        }
        return tickets.findByCode(parsed.code())
                .map(t -> new Verification(result(t), parsed.signed(), view(t, Locale.FRENCH, false), t.getEvent().isPast(clock.instant())))
                .orElse(new Verification("UNKNOWN", parsed.signed(), null, false));
    }

    /** Valide l'entrée : 409 si le billet a déjà servi ou est annulé (verrou ligne contre le double scan). */
    public Verification checkIn(String input) {
        var parsed = signer.parse(input).orElseThrow(() -> ApiException.notFound("tickets.unknown", "Unknown ticket."));
        if (parsed.signed() && !parsed.authentic()) {
            throw ApiException.unprocessable("tickets.forged", "This QR code is not a genuine NOT CLASSIC ticket.");
        }
        Ticket t = tickets.findByCodeForUpdate(parsed.code())
                .orElseThrow(() -> ApiException.notFound("tickets.unknown", "Unknown ticket."));
        if (t.getStatus() != Ticket.Status.VALID) {
            throw ApiException.conflict(t.getStatus() == Ticket.Status.USED ? "tickets.already-used" : "tickets.cancelled",
                    t.getStatus() == Ticket.Status.USED ? "Ticket already used at " + t.getCheckedInAt() + "." : "Ticket cancelled.");
        }
        t.checkIn(clock.instant(), CurrentUser.idOrNull());
        log.info("Ticket {} checked in", t.getCode());
        return new Verification("CHECKED_IN", parsed.signed(), view(t, Locale.FRENCH, false), t.getEvent().isPast(clock.instant()));
    }

    private static String result(Ticket t) {
        return switch (t.getStatus()) {
            case VALID -> "VALID";
            case USED -> "ALREADY_USED";
            case CANCELLED -> "CANCELLED";
        };
    }

    private TicketView view(Ticket t, Locale locale, boolean withImage) {
        var e = t.getEvent();
        String payload = signer.payload(t.getCode());
        return new TicketView(t.getCode(), payload, withImage ? QrCodes.dataUri(payload, QR_SIZE) : null,
                t.getStatus().name(), e.getSlug(), LocalizedText.resolve(e.getTitle(), locale), e.getVenueName(), e.getCity(),
                e.getStartsAt(), e.getEndsAt(), e.getCoverImageUrl(), LocalizedText.resolve(t.getTier().getName(), locale),
                t.getHolderName(), t.getIncludedItem(), t.getOrderId(), t.getCheckedInAt());
    }
}
