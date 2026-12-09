package com.notclassic.events.api.dto;

import com.notclassic.catalog.api.dto.CatalogDtos.IncludedProductDto;
import com.notclassic.events.domain.EventStatus;
import com.notclassic.shared.api.LocalizedTextRequired;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.Slugs;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** DTO de OUR EVENTS : publics (textes résolus) et back-office (textes fr/en). */
public final class EventDtos {

    private EventDtos() {
    }

    // ---------- Public ----------

    public record EventSummaryDto(Long id, String slug, String title, String subtitle, String venueName, String city,
                                  Instant startsAt, Instant endsAt, String coverImageUrl, String status, boolean past,
                                  boolean featured, MoneyDto fromPrice, boolean soldOut, boolean onSale) {
    }

    /** remaining : exposé seulement quand il reste peu de places (rareté), sinon null. */
    public record TierDto(Long id, String name, String description, MoneyDto price, boolean onSale, boolean soldOut,
                          Integer remaining, int maxPerOrder, Instant salesStart, Instant salesEnd,
                          IncludedProductDto includedProduct) {
    }

    public record EventDetailDto(Long id, String slug, String title, String subtitle, String description,
                                 String venueName, String address, String city, String countryCode, Instant startsAt,
                                 Instant endsAt, String coverImageUrl, String status, boolean past, List<TierDto> tiers) {
    }

    // ---------- Back-office ----------

    public record EventRequest(
            @Pattern(regexp = Slugs.REGEX) @Size(max = 120) String slug,
            @NotNull @LocalizedTextRequired(maxLength = 160) Map<String, String> title,
            @LocalizedTextRequired(maxLength = 200) Map<String, String> subtitle,
            @LocalizedTextRequired(maxLength = 8000) Map<String, String> description,
            @NotBlank @Size(max = 160) String venueName,
            @Size(max = 255) String address,
            @NotBlank @Size(max = 120) String city,
            @Pattern(regexp = "^[A-Z]{2}$") String countryCode,
            @NotNull Instant startsAt,
            Instant endsAt,
            @Size(max = 2048) String coverImageUrl,
            @NotNull EventStatus status,
            boolean featured
    ) {
    }

    public record TierRequest(
            @NotNull @LocalizedTextRequired(maxLength = 120) Map<String, String> name,
            @LocalizedTextRequired(maxLength = 1000) Map<String, String> description,
            @NotNull @PositiveOrZero Long price,
            @NotNull @Min(1) @Max(100_000) Integer quantity,
            @Min(1) @Max(50) Integer maxPerOrder,
            Instant salesStart,
            Instant salesEnd,
            Long includedProductId,
            @Min(0) Integer position,
            Boolean active
    ) {
    }

    public record TierResponse(Long id, Map<String, String> name, Map<String, String> description, MoneyDto price,
                               int quantity, int soldQuantity, int reservedQuantity, int remaining, int maxPerOrder,
                               Instant salesStart, Instant salesEnd, Long includedProductId, int position,
                               boolean active) {
    }

    public record EventResponse(Long id, String slug, Map<String, String> title, Map<String, String> subtitle,
                                Map<String, String> description, String venueName, String address, String city,
                                String countryCode, Instant startsAt, Instant endsAt, String coverImageUrl,
                                String status, boolean featured, int ticketsSold, int capacity,
                                List<TierResponse> tiers, Instant updatedAt) {
    }
}
