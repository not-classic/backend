package com.notclassic.events.application;

import com.notclassic.events.domain.Event;
import com.notclassic.events.domain.TicketTier;
import com.notclassic.events.infrastructure.TicketTierRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.shared.domain.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/** API publique de la billetterie pour la commande : réservation des places, vente, libération, remboursement. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TicketingService {

    private final TicketTierRepository tiers;
    private final Clock clock;

    /** includedProductId : article NOT CLASSIC inclus (sa variante est choisie par le client). */
    public record TierSnapshot(Long tierId, String eventSlug, String eventTitle, String tierName, Instant startsAt,
                               String coverImageUrl, Money price, Long includedProductId, int maxPerOrder,
                               int remaining, boolean onSale) {
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public Optional<TierSnapshot> describe(Long tierId, Locale locale) {
        return tiers.findById(tierId).map(t -> snapshot(t, locale));
    }

    public TierSnapshot reserve(Long tierId, int count, Locale locale) {
        TicketTier t = lock(tierId);
        TierSnapshot s = snapshot(t, locale);
        if (!s.onSale()) {
            throw ApiException.conflict("tickets.not-on-sale", s.tierName() + " tickets are not on sale.");
        }
        if (count > t.getMaxPerOrder()) {
            throw ApiException.unprocessable("tickets.max-per-order", "At most " + t.getMaxPerOrder() + " tickets per order.");
        }
        if (count > t.remaining()) {
            throw ApiException.conflict("tickets.insufficient", "Only " + t.remaining() + " tickets left for " + s.tierName() + ".");
        }
        t.reserve(count);
        return s;
    }

    public void confirm(Long tierId, int count) {
        lock(tierId).confirm(count);
    }

    public void release(Long tierId, int count) {
        lock(tierId).release(count);
    }

    public void refund(Long tierId, int count) {
        lock(tierId).refund(count);
    }

    private TicketTier lock(Long tierId) {
        return tiers.findForUpdate(tierId)
                .orElseThrow(() -> ApiException.unprocessable("tickets.unknown-tier", "Unknown ticket category " + tierId + "."));
    }

    private TierSnapshot snapshot(TicketTier t, Locale locale) {
        Event e = t.getEvent();
        return new TierSnapshot(t.getId(), e.getSlug(), LocalizedText.resolve(e.getTitle(), locale),
                LocalizedText.resolve(t.getName(), locale), e.getStartsAt(), e.getCoverImageUrl(), t.price(),
                t.getIncludedProductId(), t.getMaxPerOrder(), t.remaining(), t.isOnSale(clock.instant()));
    }
}
