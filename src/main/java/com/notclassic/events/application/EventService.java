package com.notclassic.events.application;

import com.notclassic.catalog.api.dto.CatalogDtos.IncludedProductDto;
import com.notclassic.catalog.application.CatalogQueryService;
import com.notclassic.events.api.dto.EventDtos.EventDetailDto;
import com.notclassic.events.api.dto.EventDtos.EventRequest;
import com.notclassic.events.api.dto.EventDtos.EventResponse;
import com.notclassic.events.api.dto.EventDtos.EventSummaryDto;
import com.notclassic.events.api.dto.EventDtos.TierDto;
import com.notclassic.events.api.dto.EventDtos.TierRequest;
import com.notclassic.events.api.dto.EventDtos.TierResponse;
import com.notclassic.events.domain.Event;
import com.notclassic.events.domain.EventStatus;
import com.notclassic.events.domain.TicketTier;
import com.notclassic.events.infrastructure.EventRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.shared.domain.Money;
import com.notclassic.shared.domain.Slugs;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** OUR EVENTS : lecture publique et gestion back-office des événements et de leur billetterie. */
@Service
@RequiredArgsConstructor
@Transactional
public class EventService {

    /** En dessous de ce nombre de places restantes, on l'affiche (rareté). */
    static final int SCARCITY_THRESHOLD = 30;

    private final EventRepository events;
    private final CatalogQueryService catalog;
    private final Clock clock;

    // ---------- Public ----------

    /** Événements publiés et annulés récents : à venir (les plus proches d'abord), puis passés (les plus récents). */
    @Transactional(readOnly = true)
    public List<EventSummaryDto> list(Locale locale) {
        Instant now = clock.instant();
        List<Event> visible = events.findAllByOrderByStartsAtDesc().stream()
                .filter(e -> e.getStatus() != EventStatus.DRAFT).toList();
        return java.util.stream.Stream.concat(
                        visible.stream().filter(e -> !e.isPast(now)).sorted(Comparator.comparing(Event::getStartsAt)),
                        visible.stream().filter(e -> e.isPast(now)))
                .map(e -> toSummary(e, now, locale)).toList();
    }

    @Transactional(readOnly = true)
    public EventDetailDto detail(String slug, Locale locale) {
        Instant now = clock.instant();
        Event e = events.findBySlugAndStatusIn(slug, List.of(EventStatus.PUBLISHED, EventStatus.CANCELLED))
                .orElseThrow(() -> ApiException.notFound("events.not-found", "Event not found."));
        Map<Long, IncludedProductDto> included = catalog.includedProducts(
                e.getTiers().stream().map(TicketTier::getIncludedProductId).filter(Objects::nonNull).distinct().toList(), locale);
        List<TierDto> tiers = e.getTiers().stream().filter(TicketTier::isActive).map(t -> new TierDto(
                t.getId(), LocalizedText.resolve(t.getName(), locale), LocalizedText.resolve(t.getDescription(), locale),
                MoneyDto.from(t.price()), t.isOnSale(now), t.isSoldOut(),
                t.remaining() <= SCARCITY_THRESHOLD ? t.remaining() : null, t.getMaxPerOrder(), t.getSalesStart(),
                t.getSalesEnd(), t.getIncludedProductId() == null ? null : included.get(t.getIncludedProductId()))).toList();
        return new EventDetailDto(e.getId(), e.getSlug(), LocalizedText.resolve(e.getTitle(), locale),
                LocalizedText.resolve(e.getSubtitle(), locale), LocalizedText.resolve(e.getDescription(), locale),
                e.getVenueName(), e.getAddress(), e.getCity(), e.getCountryCode(), e.getStartsAt(), e.getEndsAt(),
                e.getCoverImageUrl(), e.getStatus().name(), e.isPast(now), tiers);
    }

    private EventSummaryDto toSummary(Event e, Instant now, Locale locale) {
        List<TicketTier> active = e.getTiers().stream().filter(TicketTier::isActive).toList();
        Money from = active.stream().map(TicketTier::price).min(Money::compareTo).orElse(null);
        boolean soldOut = !active.isEmpty() && active.stream().allMatch(TicketTier::isSoldOut);
        boolean onSale = active.stream().anyMatch(t -> t.isOnSale(now));
        return new EventSummaryDto(e.getId(), e.getSlug(), LocalizedText.resolve(e.getTitle(), locale),
                LocalizedText.resolve(e.getSubtitle(), locale), e.getVenueName(), e.getCity(), e.getStartsAt(),
                e.getEndsAt(), e.getCoverImageUrl(), e.getStatus().name(), e.isPast(now), e.isFeatured(),
                MoneyDto.from(from), soldOut, onSale);
    }

    // ---------- Back-office ----------

    @Transactional(readOnly = true)
    public List<EventResponse> adminList() {
        return events.findAllByOrderByStartsAtDesc().stream().map(EventService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public EventResponse adminGet(Long id) {
        return toResponse(load(id));
    }

    public EventResponse create(EventRequest req) {
        String slug = req.slug() != null ? req.slug() : Slugs.slugify(req.title().get("fr"));
        if (!Slugs.isValid(slug)) {
            throw ApiException.unprocessable("events.invalid-slug", "A valid slug could not be derived from the title.");
        }
        if (events.existsBySlug(slug)) {
            throw ApiException.conflict("events.slug-taken", "Another event already uses this slug.");
        }
        Event e = new Event();
        e.setSlug(slug);
        apply(e, req);
        return toResponse(events.save(e));
    }

    public EventResponse update(Long id, EventRequest req) {
        Event e = load(id);
        if (req.slug() != null && !req.slug().equals(e.getSlug())) {
            if (events.existsBySlugAndIdNot(req.slug(), id)) {
                throw ApiException.conflict("events.slug-taken", "Another event already uses this slug.");
            }
            e.setSlug(req.slug());
        }
        apply(e, req);
        return toResponse(e);
    }

    /** Refusée si des billets ont été vendus : annuler l'événement à la place (statut CANCELLED). */
    public void delete(Long id) {
        Event e = load(id);
        if (e.ticketsSold() > 0) {
            throw ApiException.conflict("events.tickets-sold", "Tickets were sold for this event: cancel it instead.");
        }
        events.delete(e);
        events.flush();
    }

    public EventResponse addTier(Long eventId, TierRequest req) {
        Event e = load(eventId);
        TicketTier tier = new TicketTier();
        applyTier(tier, req);
        e.addTier(tier);
        events.flush();
        return toResponse(e);
    }

    public EventResponse updateTier(Long eventId, Long tierId, TierRequest req) {
        Event e = load(eventId);
        applyTier(e.findTier(tierId).orElseThrow(EventService::tierNotFound), req);
        return toResponse(e);
    }

    public EventResponse deleteTier(Long eventId, Long tierId) {
        Event e = load(eventId);
        TicketTier tier = e.findTier(tierId).orElseThrow(EventService::tierNotFound);
        if (tier.getSoldQuantity() + tier.getReservedQuantity() > 0) {
            throw ApiException.conflict("events.tier-sold", "Tickets were sold in this category: deactivate it instead.");
        }
        e.getTiers().remove(tier);
        events.flush();
        return toResponse(e);
    }

    private Event load(Long id) {
        return events.findById(id).orElseThrow(() -> ApiException.notFound("events.not-found", "Event not found."));
    }

    private static void apply(Event e, EventRequest req) {
        if (req.endsAt() != null && !req.endsAt().isAfter(req.startsAt())) {
            throw ApiException.unprocessable("events.invalid-dates", "The event must end after it starts.");
        }
        e.setTitle(req.title());
        e.setSubtitle(req.subtitle());
        e.setDescription(req.description());
        e.setVenueName(req.venueName().trim());
        e.setAddress(req.address());
        e.setCity(req.city().trim());
        e.setCountryCode(req.countryCode() == null ? "BF" : req.countryCode());
        e.setStartsAt(req.startsAt());
        e.setEndsAt(req.endsAt());
        e.setCoverImageUrl(req.coverImageUrl() == null || req.coverImageUrl().isBlank() ? null : req.coverImageUrl());
        e.setStatus(req.status());
        e.setFeatured(req.featured());
    }

    private void applyTier(TicketTier t, TierRequest req) {
        if (req.salesStart() != null && req.salesEnd() != null && !req.salesEnd().isAfter(req.salesStart())) {
            throw ApiException.unprocessable("events.invalid-sales-window", "Sales must end after they start.");
        }
        if (req.includedProductId() != null && !catalog.productExists(req.includedProductId())) {
            throw ApiException.unprocessable("events.product-not-found", "Unknown included product.");
        }
        try {
            t.changeQuantity(req.quantity());
        } catch (IllegalStateException e) {
            throw ApiException.unprocessable("events.quantity-below-sold", e.getMessage());
        }
        t.setName(req.name());
        t.setDescription(req.description());
        t.setPriceMinor(req.price());
        t.setMaxPerOrder(req.maxPerOrder() == null ? 10 : req.maxPerOrder());
        t.setSalesStart(req.salesStart());
        t.setSalesEnd(req.salesEnd());
        t.setIncludedProductId(req.includedProductId());
        t.setPosition(req.position() == null ? 0 : req.position());
        t.setActive(req.active() == null || req.active());
    }

    private static ApiException tierNotFound() {
        return ApiException.notFound("events.tier-not-found", "Ticket category not found.");
    }

    private static EventResponse toResponse(Event e) {
        return new EventResponse(e.getId(), e.getSlug(), e.getTitle(), e.getSubtitle(), e.getDescription(),
                e.getVenueName(), e.getAddress(), e.getCity(), e.getCountryCode(), e.getStartsAt(), e.getEndsAt(),
                e.getCoverImageUrl(), e.getStatus().name(), e.isFeatured(), e.ticketsSold(), e.capacity(),
                e.getTiers().stream().map(t -> new TierResponse(t.getId(), t.getName(), t.getDescription(),
                        MoneyDto.from(t.price()), t.getQuantity(), t.getSoldQuantity(), t.getReservedQuantity(),
                        t.remaining(), t.getMaxPerOrder(), t.getSalesStart(), t.getSalesEnd(), t.getIncludedProductId(),
                        t.getPosition(), t.isActive())).toList(),
                e.getUpdatedAt());
    }
}
