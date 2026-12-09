package com.notclassic.events.api;

import com.notclassic.events.api.dto.EventDtos.EventDetailDto;
import com.notclassic.events.api.dto.EventDtos.EventRequest;
import com.notclassic.events.api.dto.EventDtos.EventResponse;
import com.notclassic.events.api.dto.EventDtos.EventSummaryDto;
import com.notclassic.events.api.dto.EventDtos.TierRequest;
import com.notclassic.events.application.EventService;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Events")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EventController {

    private final EventService events;

    @Operation(summary = "Published events: upcoming first, then past")
    @GetMapping("/events")
    public List<EventSummaryDto> list() {
        return events.list(LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Event page with ticket categories (and included NOT CLASSIC items)")
    @GetMapping("/events/{slug}")
    public EventDetailDto detail(@PathVariable String slug) {
        return events.detail(slug, LocaleContextHolder.getLocale());
    }

    // ---------- Back-office (ADMIN) ----------

    @Tag(name = "Admin — Events")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/events")
    public List<EventResponse> adminList() {
        return events.adminList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/events/{id}")
    public EventResponse adminGet(@PathVariable Long id) {
        return events.adminGet(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/events")
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse create(@Valid @RequestBody EventRequest request) {
        return events.create(request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/events/{id}")
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
        return events.update(id, request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/admin/events/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        events.delete(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/events/{id}/tiers")
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse addTier(@PathVariable Long id, @Valid @RequestBody TierRequest request) {
        return events.addTier(id, request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/events/{id}/tiers/{tierId}")
    public EventResponse updateTier(@PathVariable Long id, @PathVariable Long tierId, @Valid @RequestBody TierRequest request) {
        return events.updateTier(id, tierId, request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/admin/events/{id}/tiers/{tierId}")
    public EventResponse deleteTier(@PathVariable Long id, @PathVariable Long tierId) {
        return events.deleteTier(id, tierId);
    }
}
