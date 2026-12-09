package com.notclassic.promotion.api;

import com.notclassic.promotion.domain.PromoCode;
import com.notclassic.promotion.infrastructure.PromoCodeRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Codes promo (EF-41). Un code déjà utilisé n'est pas supprimable : le désactiver. */
@Tag(name = "Admin — Promotions")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/v1/admin/promo-codes")
@RequiredArgsConstructor
@Transactional
public class PromoAdminController {

    private final PromoCodeRepository codes;

    public record PromoRequest(
            @NotNull @Pattern(regexp = "^[A-Za-z0-9_-]{3,40}$") String code,
            @NotNull PromoCode.Type type,
            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100000000") BigDecimal value,
            @Pattern(regexp = "^(XOF|EUR)$") String currency,
            @PositiveOrZero Long minOrderAmount,
            Instant validFrom,
            Instant validUntil,
            @Min(1) Integer maxUses,
            Boolean active) {
    }

    public record PromoResponse(Long id, String code, String type, BigDecimal value, String currency, Long minOrderAmount,
                                Instant validFrom, Instant validUntil, Integer maxUses, int usedCount, boolean active,
                                Instant createdAt) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<PromoResponse> list() {
        return codes.findAllByOrderByCreatedAtDesc().stream().map(PromoAdminController::toResponse).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PromoResponse create(@Valid @RequestBody PromoRequest req) {
        String code = PromoCode.normalize(req.code());
        if (codes.existsByCode(code)) {
            throw ApiException.conflict("promo.code-taken", "This promo code already exists.");
        }
        PromoCode p = new PromoCode();
        apply(p, req);
        return toResponse(codes.saveAndFlush(p));
    }

    @PutMapping("/{id}")
    public PromoResponse update(@PathVariable Long id, @Valid @RequestBody PromoRequest req) {
        PromoCode p = load(id);
        if (codes.existsByCodeAndIdNot(PromoCode.normalize(req.code()), id)) {
            throw ApiException.conflict("promo.code-taken", "This promo code already exists.");
        }
        if (req.maxUses() != null && req.maxUses() < p.getUsedCount()) {
            throw ApiException.unprocessable("promo.max-uses-below-used", "The limit cannot be lower than the " + p.getUsedCount() + " uses so far.");
        }
        apply(p, req);
        return toResponse(codes.saveAndFlush(p));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        PromoCode p = load(id);
        if (p.getUsedCount() > 0) {
            throw ApiException.conflict("promo.used", "This code has been used: deactivate it instead.");
        }
        try {
            codes.delete(p);
            codes.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw ApiException.conflict("promo.used", "Orders reference this code: deactivate it instead.");
        }
    }

    private PromoCode load(Long id) {
        return codes.findById(id).orElseThrow(() -> ApiException.notFound("promo.not-found", "Promo code not found."));
    }

    private static void apply(PromoCode p, PromoRequest req) {
        if (req.type() == PromoCode.Type.PERCENTAGE && req.value().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ApiException.unprocessable("promo.invalid-percentage", "A percentage cannot exceed 100.");
        }
        if (req.type() == PromoCode.Type.FIXED_AMOUNT && req.currency() == null) {
            throw ApiException.unprocessable("promo.currency-required", "A fixed amount needs a currency.");
        }
        if (req.validFrom() != null && req.validUntil() != null && !req.validUntil().isAfter(req.validFrom())) {
            throw ApiException.unprocessable("promo.invalid-period", "The end must be after the start.");
        }
        p.setCode(PromoCode.normalize(req.code()));
        p.setType(req.type());
        p.setValue(req.value());
        p.setCurrency(req.currency() != null ? req.currency() : req.minOrderAmount() != null ? "XOF" : null);
        p.setMinOrderAmountMinor(req.minOrderAmount());
        p.setValidFrom(req.validFrom());
        p.setValidUntil(req.validUntil());
        p.setMaxUses(req.maxUses());
        p.setActive(req.active() == null || req.active());
    }

    private static PromoResponse toResponse(PromoCode p) {
        return new PromoResponse(p.getId(), p.getCode(), p.getType().name(), p.getValue(), p.getCurrency(),
                p.getMinOrderAmountMinor(), p.getValidFrom(), p.getValidUntil(), p.getMaxUses(), p.getUsedCount(),
                p.isActive(), p.getCreatedAt());
    }
}
