package com.notclassic.catalog.api;

import com.notclassic.catalog.api.dto.AdminCatalogDtos.CategoryResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CollectionResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.GarmentTypeResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.MediaResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductSummary;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.Ref;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.VariantResponse;
import com.notclassic.catalog.domain.Category;
import com.notclassic.catalog.domain.Collection;
import com.notclassic.catalog.domain.Color;
import com.notclassic.catalog.domain.GarmentType;
import com.notclassic.catalog.domain.Product;
import com.notclassic.catalog.domain.ProductMedia;
import com.notclassic.catalog.domain.ProductVariant;
import com.notclassic.catalog.domain.Size;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.domain.Money;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;
import java.util.Map;

@Mapper
public interface AdminCatalogMapper {

    CategoryResponse toResponse(Category category);

    @Mapping(target = "colorId", source = "color.id")
    MediaResponse toResponse(ProductMedia media);

    @Mapping(target = "colorId", source = "color.id")
    @Mapping(target = "colorCode", source = "color.code")
    @Mapping(target = "sizeId", source = "size.id")
    @Mapping(target = "sizeLabel", source = "size.label")
    @Mapping(target = "priceOverride", source = "priceOverrideMinor")
    @Mapping(target = "effectivePrice", expression = "java(money(variant.effectivePrice()))")
    @Mapping(target = "availableQuantity", expression = "java(variant.availableQuantity())")
    @Mapping(target = "stockLevel", expression = "java(variant.stockLevel().name())")
    VariantResponse toResponse(ProductVariant variant);

    @Mapping(target = "basePrice", expression = "java(money(product.basePrice()))")
    @Mapping(target = "categoryId", source = "product.category.id")
    @Mapping(target = "garmentTypeId", source = "product.garmentType.id")
    @Mapping(target = "collectionIds", source = "collectionIds")
    ProductResponse toResponse(Product product, List<Long> collectionIds);

    @Mapping(target = "basePrice", expression = "java(money(product.basePrice()))")
    @Mapping(target = "category", source = "category.slug")
    @Mapping(target = "variantCount", expression = "java(product.getVariants().size())")
    @Mapping(target = "totalStock", expression = "java(product.getVariants().stream().mapToInt(v -> v.getStockQuantity()).sum())")
    @Mapping(target = "thumbnailUrl", expression = "java(product.primaryImage().map(m -> m.getUrl()).orElse(null))")
    ProductSummary toSummary(Product product);

    @Mapping(target = "productIds", expression = "java(collection.products().stream().map(p -> p.getId()).toList())")
    CollectionResponse toResponse(Collection collection);

    @Mapping(target = "hex", source = "hexCode")
    Ref toRef(Color color);

    @Mapping(target = "code", source = "label")
    @Mapping(target = "name", expression = "java(java.util.Map.of(\"fr\", size.getLabel()))")
    @Mapping(target = "hex", ignore = true)
    Ref toRef(Size size);

    @Mapping(target = "hex", ignore = true)
    Ref toRef(GarmentType garmentType);

    @Mapping(target = "code", source = "slug")
    @Mapping(target = "hex", ignore = true)
    Ref toRef(Collection collection);

    @Mapping(target = "customBasePrice", expression = "java(money(garmentType.customBasePrice()))")
    @Mapping(target = "colorIds", expression = "java(garmentType.getColors().stream().map(c -> c.getId()).toList())")
    GarmentTypeResponse toResponse(GarmentType garmentType);

    default MoneyDto money(Money money) {
        return MoneyDto.from(money);
    }

    /** Copie défensive des textes traduisibles (évite de partager la Map de l'entité). */
    default Map<String, String> copy(Map<String, String> values) {
        return values == null ? null : new java.util.LinkedHashMap<>(values);
    }
}
