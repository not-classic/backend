package com.notclassic.catalog.application;

import com.notclassic.catalog.api.CatalogMapper;
import com.notclassic.catalog.api.dto.CatalogDtos.CategoryDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionDetailDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionDto;
import com.notclassic.catalog.api.dto.CatalogDtos.CollectionRefDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ColorDto;
import com.notclassic.catalog.api.dto.CatalogDtos.FacetsDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ProductCardDto;
import com.notclassic.catalog.api.dto.CatalogDtos.ProductDetailDto;
import com.notclassic.catalog.domain.Collection;
import com.notclassic.catalog.domain.CollectionProduct;
import com.notclassic.catalog.domain.Color;
import com.notclassic.catalog.domain.Product;
import com.notclassic.catalog.domain.ProductStatus;
import com.notclassic.catalog.domain.ProductVariant;
import com.notclassic.catalog.domain.Size;
import com.notclassic.catalog.infrastructure.CategoryRepository;
import com.notclassic.catalog.infrastructure.CollectionRepository;
import com.notclassic.catalog.infrastructure.ColorRepository;
import com.notclassic.catalog.infrastructure.ProductRepository;
import com.notclassic.catalog.infrastructure.ProductSpecifications;
import com.notclassic.catalog.infrastructure.ProductSpecifications.Filter;
import com.notclassic.catalog.infrastructure.SizeRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.api.PageResponse;
import com.notclassic.shared.domain.LocalizedText;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Lectures publiques du catalogue (API publique du module, utilisée aussi par {@code content} pour la HOME).
 * Seuls les produits ACTIVE et les collections actives non expirées sont visibles.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogQueryService {

    private final CategoryRepository categories;
    private final CollectionRepository collections;
    private final ProductRepository products;
    private final ColorRepository colors;
    private final SizeRepository sizes;
    private final CatalogMapper mapper;

    public List<CategoryDto> categories(Locale locale) {
        return categories.findAllByActiveTrueOrderByPositionAscIdAsc().stream()
                .map(c -> mapper.toDto(c, locale)).toList();
    }

    public List<CollectionDto> collections(Locale locale, int limit) {
        return collections.findVisible(PageRequest.of(0, limit)).stream()
                .map(c -> mapper.toDto(c, locale)).toList();
    }

    public CollectionDetailDto collection(String slug, Locale locale) {
        Collection collection = collections.findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> ApiException.notFound("catalog.collection-not-found", "Collection not found."));
        List<Product> visible = collection.products().stream()
                .filter(p -> p.getStatus() == ProductStatus.ACTIVE).toList();
        return new CollectionDetailDto(mapper.toDto(collection, locale), toCards(visible, locale));
    }

    public PageResponse<ProductCardDto> products(Filter filter, Pageable pageable, Locale locale) {
        Filter publicFilter = new Filter(ProductStatus.ACTIVE, filter.category(), filter.collection(),
                filter.collectionType(), filter.colors(), filter.sizes(), filter.minPrice(), filter.maxPrice(),
                filter.inStock(), filter.exclusive(), filter.query());
        Page<Product> page = products.findAll(ProductSpecifications.matching(publicFilter), pageable);
        Map<Long, ProductCardDto> cards = toCards(page.getContent(), locale).stream()
                .collect(Collectors.toMap(ProductCardDto::id, c -> c));
        return PageResponse.of(page, p -> cards.get(p.getId()));
    }

    public List<ProductCardDto> exclusiveProducts(int limit, Locale locale) {
        Filter filter = new Filter(ProductStatus.ACTIVE, null, null, null, null, null, null, null, null, true, null);
        return toCards(products.findAll(ProductSpecifications.matching(filter), newest(limit)).getContent(), locale);
    }

    public List<ProductCardDto> latestProducts(int limit, Locale locale) {
        Filter filter = new Filter(ProductStatus.ACTIVE, null, null, null, null, null, null, null, null, null, null);
        return toCards(products.findAll(ProductSpecifications.matching(filter), newest(limit)).getContent(), locale);
    }

    public ProductDetailDto product(String slug, Locale locale) {
        Product p = products.findBySlug(slug)
                .filter(found -> found.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> ApiException.notFound("catalog.product-not-found", "Product not found."));
        List<ProductVariant> active = p.getVariants().stream().filter(ProductVariant::isActive).toList();
        List<CollectionRefDto> refs = collections.findEntriesByProductId(p.getId()).stream()
                .map(CollectionProduct::getCollection).filter(Collection::isActive)
                .map(c -> mapper.toRef(c, locale)).toList();
        return new ProductDetailDto(
                p.getId(), p.getSlug(),
                LocalizedText.resolve(p.getName(), locale),
                LocalizedText.resolve(p.getDescription(), locale),
                LocalizedText.resolve(p.getComposition(), locale),
                LocalizedText.resolve(p.getFabricDetails(), locale),
                MoneyDto.from(p.basePrice()),
                mapper.toDto(p.getCategory(), locale),
                mapper.toDto(p.getGarmentType(), locale),
                p.isExclusive(), p.isAvailable(), refs,
                p.getMedia().stream().map(m -> mapper.toDto(m, locale)).toList(),
                distinctColors(active).stream().map(c -> mapper.toDto(c, locale)).toList(),
                active.stream().map(ProductVariant::getSize).distinct()
                        .sorted(Comparator.comparingInt(Size::getSortOrder)).map(mapper::toDto).toList(),
                active.stream().map(mapper::toDto).toList(),
                p.getGarmentType().getSizeGuide() == null ? null
                        : mapper.toDto(p.getGarmentType().getSizeGuide(), locale));
    }

    public FacetsDto facets(Locale locale) {
        return new FacetsDto(
                categories(locale),
                collections(locale, 50),
                colors.findAllByOrderByIdAsc().stream().map(c -> mapper.toDto(c, locale)).toList(),
                sizes.findAllByOrderBySortOrderAscIdAsc().stream().map(mapper::toDto).toList());
    }

    /** API publique pour le module events : articles inclus dans les billets (quel que soit leur statut boutique). */
    public Map<Long, com.notclassic.catalog.api.dto.CatalogDtos.IncludedProductDto> includedProducts(java.util.Collection<Long> ids, Locale locale) {
        Map<Long, com.notclassic.catalog.api.dto.CatalogDtos.IncludedProductDto> result = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return result;
        }
        for (Product p : products.findAllById(ids)) {
            List<com.notclassic.catalog.api.dto.CatalogDtos.IncludedOptionDto> options = p.getVariants().stream()
                    .filter(ProductVariant::isActive)
                    .sorted(Comparator.comparingInt(v -> v.getSize().getSortOrder()))
                    .map(v -> new com.notclassic.catalog.api.dto.CatalogDtos.IncludedOptionDto(v.getId(),
                            LocalizedText.resolve(v.getColor().getName(), locale), v.getSize().getLabel(), v.isAvailable()))
                    .toList();
            result.put(p.getId(), new com.notclassic.catalog.api.dto.CatalogDtos.IncludedProductDto(p.getId(), p.getSlug(),
                    LocalizedText.resolve(p.getName(), locale), p.primaryImage().map(m -> m.getUrl()).orElse(null), options));
        }
        return result;
    }

    /** Existence d'un produit (validation des billets côté back-office). */
    public boolean productExists(Long id) {
        return products.existsById(id);
    }

    private List<ProductCardDto> toCards(List<Product> list, Locale locale) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, List<CollectionRefDto>> refsByProduct = new LinkedHashMap<>();
        collections.findEntriesByProductIds(list.stream().map(Product::getId).toList()).stream()
                .filter(cp -> cp.getCollection().isActive())
                .forEach(cp -> refsByProduct.computeIfAbsent(cp.getProduct().getId(), k -> new java.util.ArrayList<>())
                        .add(mapper.toRef(cp.getCollection(), locale)));
        return list.stream().map(p -> {
            List<ProductVariant> active = p.getVariants().stream().filter(ProductVariant::isActive).toList();
            List<ColorDto> colorDtos = distinctColors(active).stream().map(c -> mapper.toDto(c, locale)).toList();
            return new ProductCardDto(
                    p.getId(), p.getSlug(), LocalizedText.resolve(p.getName(), locale),
                    MoneyDto.from(p.basePrice()), p.getCategory().getSlug(), p.isExclusive(), p.isAvailable(),
                    refsByProduct.getOrDefault(p.getId(), List.of()),
                    p.primaryImage().map(m -> mapper.toDto(m, locale)).orElse(null),
                    p.hoverImage().map(m -> mapper.toDto(m, locale)).orElse(null),
                    colorDtos);
        }).toList();
    }

    private static List<Color> distinctColors(List<ProductVariant> variants) {
        Map<Long, Color> byId = new LinkedHashMap<>();
        variants.forEach(v -> byId.putIfAbsent(v.getColor().getId(), v.getColor()));
        return List.copyOf(byId.values());
    }

    private static Pageable newest(int limit) {
        return PageRequest.of(0, limit, Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id")));
    }
}
