package com.notclassic.catalog.api;

import com.notclassic.catalog.api.dto.CatalogDtos.CategoryDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionDetailDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionDto;
import com.notclassic.catalog.api.dto.CatalogDtos.FacetsDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ProductCardDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ProductDetailDto;
import com.notclassic.catalog.application.CatalogQueryService;
import com.notclassic.catalog.domain.CollectionType;
import com.notclassic.catalog.infrastructure.ProductSpecifications.Filter;
import com.notclassic.shared.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Catalog")
@Validated
@RestController
@RequestMapping("/api/v1/catalog")
@RequiredArgsConstructor
public class CatalogController {

    private final CatalogQueryService catalog;

    @Operation(summary = "Active categories")
    @GetMapping("/categories")
    public List<CategoryDto> categories() {
        return catalog.categories(LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Visible collections (featured first)")
    @GetMapping("/collections")
    public List<CollectionDto> collections() {
        return catalog.collections(LocaleContextHolder.getLocale(), 50);
    }

    @Operation(summary = "Collection with its products")
    @GetMapping("/collections/{slug}")
    public CollectionDetailDto collection(@PathVariable String slug) {
        return catalog.collection(slug, LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Values available for shop filters")
    @GetMapping("/facets")
    public FacetsDto facets() {
        return catalog.facets(LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Filtered product list",
            description = "sort: createdAt,desc (default) | price,asc | price,desc. color/size are repeatable codes.")
    @GetMapping("/products")
    public PageResponse<ProductCardDto> products(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String collection,
            @RequestParam(required = false) CollectionType collectionType,
            @RequestParam(required = false) List<String> color,
            @RequestParam(required = false) List<String> size,
            @RequestParam(required = false) @PositiveOrZero Long minPrice,
            @RequestParam(required = false) @PositiveOrZero Long maxPrice,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) Boolean exclusive,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            // « size » est le filtre de taille (contrat de la route) : la taille de page passe par « pageSize »
            @RequestParam(defaultValue = "20") @Min(1) @Max(60) int pageSize,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        Filter filter = new Filter(null, category, collection, collectionType, color, size,
                minPrice, maxPrice, inStock, exclusive, q);
        return catalog.products(filter, PageRequest.of(page, pageSize, parseSort(sort)), LocaleContextHolder.getLocale());
    }

    @Operation(summary = "Full product page")
    @GetMapping("/products/{slug}")
    public ProductDetailDto product(@PathVariable String slug) {
        return catalog.product(slug, LocaleContextHolder.getLocale());
    }

    /** Liste blanche des tris exposés : évite de trier sur n'importe quelle colonne. */
    static Sort parseSort(String sort) {
        String[] parts = sort.split(",");
        boolean asc = parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc");
        Sort.Direction dir = asc ? Sort.Direction.ASC : Sort.Direction.DESC;
        return switch (parts[0].trim()) {
            case "price" -> Sort.by(dir, "basePriceMinor").and(Sort.by(Sort.Direction.DESC, "id"));
            // Produits publics = ACTIVE, donc published_at toujours renseigné (nullsLast non supporté par les Specifications)
            default -> Sort.by(dir, "publishedAt").and(Sort.by(Sort.Direction.DESC, "id"));
        };
    }
}
