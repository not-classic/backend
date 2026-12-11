package com.notclassic.studio.api;

import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.ApiException;
import com.notclassic.studio.api.dto.StudioDtos.CustomizationDto;
import com.notclassic.studio.api.dto.StudioDtos.CustomizationRequest;
import com.notclassic.studio.api.dto.StudioDtos.DesignDto;
import com.notclassic.studio.api.dto.StudioDtos.GarmentTypeSummaryDto;
import com.notclassic.studio.api.dto.StudioDtos.QuoteDto;
import com.notclassic.studio.api.dto.StudioDtos.QuoteRequest;
import com.notclassic.studio.api.dto.StudioDtos.StudioConfigDto;
import com.notclassic.studio.application.CustomizationService;
import com.notclassic.studio.application.StudioQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Custom Studio")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StudioController {

    private final StudioQueryService studio;
    private final CustomizationService customizations;

    @Operation(summary = "Customizable garment types")
    @GetMapping("/studio/garment-types")
    public List<GarmentTypeSummaryDto> garmentTypes() {
        return studio.garmentTypes(LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Mockups, zones, colours, sizes and base price of a garment type")
    @GetMapping("/studio/garment-types/{id}/config")
    public StudioConfigDto config(@PathVariable Long id) {
        return studio.config(id, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Design library, filterable by compatible zone code, garment type and tag")
    @GetMapping("/designs")
    public List<DesignDto> designs(@RequestParam(required = false) String zone,
                                   @RequestParam(required = false) Long garmentTypeId,
                                   @RequestParam(required = false) String tag) {
        return studio.designs(zone, garmentTypeId, tag, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Server-side price of a configuration (validated)")
    @PostMapping("/studio/quote")
    public QuoteDto quote(@Valid @RequestBody QuoteRequest request) {
        return customizations.quote(request);
    }

    @Operation(summary = "Freeze a creation (previews stored, price recomputed); save=true returns a share token")
    @PostMapping("/customizations")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomizationDto create(@Valid @RequestBody CustomizationRequest request) {
        return customizations.create(request, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Shared creation")
    @GetMapping("/customizations/{shareToken}")
    public CustomizationDto shared(@PathVariable String shareToken) {
        return customizations.byShareToken(shareToken, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Creations saved by the signed-in customer")
    @GetMapping("/me/customizations")
    public List<CustomizationDto> mine() {
        Long userId = CurrentUser.idOrNull();
        if (userId == null) {
            throw ApiException.unauthorized("unauthorized", "Authentication required.");
        }
        return customizations.mine(userId, LocaleContextHolder.getLocale());
    }
}
