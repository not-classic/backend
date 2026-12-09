package com.notclassic.catalog.api.dto;

import com.notclassic.shared.api.MoneyDto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** DTO publics du catalogue : textes déjà résolus dans la langue de la requête (Accept-Language). */
public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryDto(Long id, String slug, String name) {
    }

    public record ColorDto(Long id, String code, String name, String hex) {
    }

    public record SizeDto(Long id, String label) {
    }

    public record MediaDto(Long id, String url, String type, String view, String alt,
                           Integer width, Integer height, Long colorId) {
    }

    public record CollectionRefDto(String slug, String name, String type) {
    }

    public record CollectionDto(Long id, String slug, String name, String description, String type,
                                LocalDate launchDate, LocalDate endDate, boolean featured, String coverMediaUrl) {
    }

    public record CollectionDetailDto(CollectionDto collection, List<ProductCardDto> products) {
    }

    /** Carte produit de la grille SHOP : visuel principal + visuel de survol, pastilles couleur. */
    public record ProductCardDto(Long id, String slug, String name, MoneyDto price, String category,
                                 boolean exclusive, boolean available, List<CollectionRefDto> collections,
                                 MediaDto image, MediaDto hoverImage, List<ColorDto> colors) {
    }

    /** Disponibilité par variante (EF-10, EF-13) ; la quantité exacte n'est exposée qu'en stock faible. */
    public record VariantDto(Long id, String sku, Long colorId, Long sizeId, MoneyDto price,
                             boolean available, String stockLevel, Integer remaining) {
    }

    public record GarmentTypeDto(String code, String name) {
    }

    public record SizeGuideDto(Map<String, Object> measurements, String note) {
    }

    public record ProductDetailDto(Long id, String slug, String name, String description, String composition,
                                   String fabricDetails, MoneyDto price, CategoryDto category,
                                   GarmentTypeDto garmentType, boolean exclusive, boolean available,
                                   List<CollectionRefDto> collections, List<MediaDto> media,
                                   List<ColorDto> colors, List<SizeDto> sizes, List<VariantDto> variants,
                                   SizeGuideDto sizeGuide) {
    }

    /** Article inclus dans un billet d'événement : visuel et déclinaisons (taille / couleur) au choix. */
    public record IncludedProductDto(Long id, String slug, String name, String imageUrl, List<IncludedOptionDto> options) {
    }

    public record IncludedOptionDto(Long variantId, String colorName, String sizeLabel, boolean available) {
    }

    /** Valeurs disponibles pour les filtres de la boutique. */
    public record FacetsDto(List<CategoryDto> categories, List<CollectionDto> collections,
                            List<ColorDto> colors, List<SizeDto> sizes) {
    }
}
