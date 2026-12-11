package com.notclassic.catalog.api.dto;

import com.notclassic.catalog.domain.CollectionType;
import com.notclassic.catalog.domain.MediaType;
import com.notclassic.catalog.domain.MediaView;
import com.notclassic.catalog.domain.ProductStatus;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** DTO du back-office : les textes traduisibles circulent en {"fr": "...", "en": "..."}. */
public final class AdminCatalogDtos {

    private AdminCatalogDtos() {
    }

    // ---------- Produits ----------

    public record ProductRequest(
            @Pattern(regexp = Slugs.REGEX) @Size(max = 160) String slug,
            @NotNull @LocalizedTextRequired(maxLength = 160) Map<String, String> name,
            @LocalizedTextRequired Map<String, String> description,
            @LocalizedTextRequired(maxLength = 500) Map<String, String> composition,
            @LocalizedTextRequired Map<String, String> fabricDetails,
            @NotNull @PositiveOrZero Long basePrice,
            @Pattern(regexp = "^(XOF|EUR)$") String currency,
            boolean exclusive,
            @NotNull Long categoryId,
            @NotNull Long garmentTypeId,
            List<Long> collectionIds
    ) {
    }

    public record StatusRequest(@NotNull ProductStatus status) {
    }

    public record ProductSummary(Long id, String slug, Map<String, String> name, String status, MoneyDto basePrice,
                                 boolean exclusive, String category, int variantCount, int totalStock,
                                 String thumbnailUrl, Instant updatedAt) {
    }

    public record ProductResponse(Long id, String slug, Map<String, String> name, Map<String, String> description,
                                  Map<String, String> composition, Map<String, String> fabricDetails, MoneyDto basePrice,
                                  String status, boolean exclusive, Long categoryId, Long garmentTypeId,
                                  List<Long> collectionIds, List<VariantResponse> variants,
                                  List<MediaResponse> media, Instant publishedAt, Instant createdAt,
                                  Instant updatedAt) {
    }

    // ---------- Variantes ----------

    public record VariantRequest(
            @NotNull Long colorId,
            @NotNull Long sizeId,
            @Pattern(regexp = "^[A-Z0-9_-]{3,64}$") String sku,
            @PositiveOrZero Long priceOverride,
            @NotNull @Min(0) @Max(100_000) Integer stockQuantity,
            @Min(0) @Max(10_000) Integer lowStockThreshold,
            Boolean active
    ) {
    }

    public record VariantResponse(Long id, String sku, Long colorId, String colorCode, Long sizeId, String sizeLabel,
                                  Long priceOverride, MoneyDto effectivePrice, int stockQuantity,
                                  int reservedQuantity, int availableQuantity, int lowStockThreshold,
                                  boolean active, String stockLevel) {
    }

    // ---------- Médias ----------

    public record MediaRequest(
            @NotBlank @Size(max = 2048) String url,
            MediaType type,
            MediaView view,
            @Min(0) Integer position,
            @LocalizedTextRequired(maxLength = 300) Map<String, String> altText,
            Long colorId,
            @Min(1) Integer width,
            @Min(1) Integer height
    ) {
    }

    public record MediaResponse(Long id, String url, String type, String view, int position,
                                Map<String, String> altText, Long colorId, Integer width, Integer height) {
    }

    // ---------- Catégories ----------

    public record CategoryRequest(
            @NotBlank @Pattern(regexp = Slugs.REGEX) @Size(max = 120) String slug,
            @NotNull @LocalizedTextRequired(maxLength = 120) Map<String, String> name,
            @Min(0) Integer position,
            Boolean active
    ) {
    }

    public record CategoryResponse(Long id, String slug, Map<String, String> name, int position, boolean active) {
    }

    // ---------- Collections ----------

    public record CollectionRequest(
            @Pattern(regexp = Slugs.REGEX) @Size(max = 120) String slug,
            @NotNull @LocalizedTextRequired(maxLength = 120) Map<String, String> name,
            @LocalizedTextRequired Map<String, String> description,
            @NotNull CollectionType type,
            LocalDate launchDate,
            LocalDate endDate,
            boolean featured,
            @Size(max = 2048) String coverMediaUrl,
            @Min(0) Integer position,
            Boolean active,
            List<Long> productIds
    ) {
    }

    public record CollectionResponse(Long id, String slug, Map<String, String> name, Map<String, String> description,
                                     String type, LocalDate launchDate, LocalDate endDate, boolean featured,
                                     String coverMediaUrl, int position, boolean active, List<Long> productIds) {
    }

    // ---------- Types de vêtement (prix de base du Custom Studio, couleurs proposées) ----------

    public record GarmentTypeRequest(
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$") String code,
            @NotNull @LocalizedTextRequired(maxLength = 80) Map<String, String> name,
            @NotNull @PositiveOrZero Long customBasePrice,
            @Pattern(regexp = "^(XOF|EUR)$") String currency,
            boolean customizable,
            @Min(0) Integer position,
            Boolean active,
            List<Long> colorIds
    ) {
    }

    public record GarmentTypeResponse(Long id, String code, Map<String, String> name, MoneyDto customBasePrice,
                                      boolean customizable, int position, boolean active, List<Long> colorIds) {
    }

    // ---------- Données de référence (formulaires admin) ----------

    public record ReferenceData(List<CategoryResponse> categories, List<Ref> colors, List<Ref> sizes,
                                List<Ref> garmentTypes, List<Ref> collections) {
    }

    /** Élément de liste déroulante : id, code, libellés fr/en, couleur hex éventuelle. */
    public record Ref(Long id, String code, Map<String, String> name, String hex) {
    }
}
