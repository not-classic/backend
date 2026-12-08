package com.notclassic.catalog.api;

import com.notclassic.catalog.api.dto.CatalogDtos.CategoryDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionRefDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ColorDto;
import com.notclassic.catalog.api.dto.CatalogDtos.GarmentTypeDto;
import com.notclassic.catalog.api.dto.CatalogDtos.MediaDto;
import com.notclassic.catalog.api.dto.CatalogDtos.SizeDto;
import com.notclassic.catalog.api.dto.CatalogDtos.SizeGuideDto;
import com.notclassic.catalog.api.dto.CatalogDtos.VariantDto;
import com.notclassic.catalog.domain.Category;
import com.notclassic.catalog.domain.Collection;
import com.notclassic.catalog.domain.Color;
import com.notclassic.catalog.domain.GarmentType;
import com.notclassic.catalog.domain.ProductMedia;
import com.notclassic.catalog.domain.ProductVariant;
import com.notclassic.catalog.domain.Size;
import com.notclassic.catalog.domain.SizeGuide;
import com.notclassic.catalog.domain.StockLevel;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.shared.domain.Money;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Locale;
import java.util.Map;

/** Entités catalogue → DTO publics, textes résolus dans la langue demandée. */
@Mapper
public interface CatalogMapper {

    CategoryDto toDto(Category category, @Context Locale locale);

    @Mapping(target = "hex", source = "hexCode")
    ColorDto toDto(Color color, @Context Locale locale);

    SizeDto toDto(Size size);

    @Mapping(target = "alt", source = "altText")
    @Mapping(target = "colorId", source = "color.id")
    MediaDto toDto(ProductMedia media, @Context Locale locale);

    CollectionDto toDto(Collection collection, @Context Locale locale);

    CollectionRefDto toRef(Collection collection, @Context Locale locale);

    GarmentTypeDto toDto(GarmentType garmentType, @Context Locale locale);

    SizeGuideDto toDto(SizeGuide sizeGuide, @Context Locale locale);

    @Mapping(target = "colorId", source = "color.id")
    @Mapping(target = "sizeId", source = "size.id")
    @Mapping(target = "price", expression = "java(money(variant.effectivePrice()))")
    @Mapping(target = "available", expression = "java(variant.isAvailable())")
    @Mapping(target = "stockLevel", expression = "java(variant.stockLevel().name())")
    @Mapping(target = "remaining", expression = "java(remaining(variant))")
    VariantDto toDto(ProductVariant variant);

    default String localize(Map<String, String> values, @Context Locale locale) {
        return LocalizedText.resolve(values, locale);
    }

    default MoneyDto money(Money money) {
        return MoneyDto.from(money);
    }

    default Integer remaining(ProductVariant variant) {
        return variant.stockLevel() == StockLevel.LOW_STOCK ? variant.availableQuantity() : null;
    }
}
