package com.notclassic.shipping.api;

import com.notclassic.shared.api.LocalizedTextRequired;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.config.OpenApiConfig;
import com.notclassic.shipping.application.ShippingAdminService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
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
import java.util.Map;

/** Zones et modes de livraison (RG-08), modifiables sans redéploiement. */
@Tag(name = "Admin — Shipping")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class ShippingAdminController {

    private final ShippingAdminService service;

    public record ZoneRequest(
            @NotBlank @Pattern(regexp = "^[A-Z0-9_-]{2,40}$") String code,
            @NotNull @LocalizedTextRequired(maxLength = 120) Map<String, String> name,
            List<@Pattern(regexp = "^[A-Z]{2}$") String> countryCodes,
            List<@NotBlank @Size(max = 120) String> cities,
            @Min(0) Integer position,
            Boolean active) {
    }

    public record MethodRequest(
            @NotNull Long zoneId,
            @NotBlank @Pattern(regexp = "^[A-Z0-9_-]{2,40}$") String code,
            @NotNull @LocalizedTextRequired(maxLength = 120) Map<String, String> name,
            @NotNull @PositiveOrZero Long fee,
            @PositiveOrZero Long freeAbove,
            @Pattern(regexp = "^(XOF|EUR)$") String currency,
            @NotNull @Min(0) @Max(90) Integer minDays,
            @NotNull @Min(0) @Max(90) Integer maxDays,
            boolean cashOnDelivery,
            @Min(0) Integer position,
            Boolean active) {
    }

    public record MethodResponse(Long id, Long zoneId, String code, Map<String, String> name, MoneyDto fee,
                                 MoneyDto freeAbove, int minDays, int maxDays, boolean cashOnDelivery, int position,
                                 boolean active) {
    }

    public record ZoneResponse(Long id, String code, Map<String, String> name, List<String> countryCodes,
                               List<String> cities, int position, boolean active, List<MethodResponse> methods) {
    }

    @GetMapping("/shipping-zones")
    public List<ZoneResponse> zones() {
        return service.zones();
    }

    @PostMapping("/shipping-zones")
    @ResponseStatus(HttpStatus.CREATED)
    public ZoneResponse createZone(@Valid @RequestBody ZoneRequest request) {
        return service.createZone(request);
    }

    @PutMapping("/shipping-zones/{id}")
    public ZoneResponse updateZone(@PathVariable Long id, @Valid @RequestBody ZoneRequest request) {
        return service.updateZone(id, request);
    }

    @DeleteMapping("/shipping-zones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteZone(@PathVariable Long id) {
        service.deleteZone(id);
    }

    @PostMapping("/shipping-methods")
    @ResponseStatus(HttpStatus.CREATED)
    public ZoneResponse createMethod(@Valid @RequestBody MethodRequest request) {
        return service.createMethod(request);
    }

    @PutMapping("/shipping-methods/{id}")
    public ZoneResponse updateMethod(@PathVariable Long id, @Valid @RequestBody MethodRequest request) {
        return service.updateMethod(id, request);
    }

    @DeleteMapping("/shipping-methods/{id}")
    public ZoneResponse deleteMethod(@PathVariable Long id) {
        return service.deleteMethod(id);
    }
}
