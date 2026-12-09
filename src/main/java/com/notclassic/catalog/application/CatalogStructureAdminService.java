package com.notclassic.catalog.application;

import com.notclassic.catalog.api.AdminCatalogMapper;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CategoryRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CategoryResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CollectionRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.CollectionResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.GarmentTypeRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.GarmentTypeResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ReferenceData;
import com.notclassic.catalog.domain.Category;
import com.notclassic.catalog.domain.Collection;
import com.notclassic.catalog.domain.Color;
import com.notclassic.catalog.domain.GarmentType;
import com.notclassic.catalog.domain.Product;
import com.notclassic.catalog.infrastructure.CategoryRepository;
import com.notclassic.catalog.infrastructure.CollectionRepository;
import com.notclassic.catalog.infrastructure.ColorRepository;
import com.notclassic.catalog.infrastructure.GarmentTypeRepository;
import com.notclassic.catalog.infrastructure.ProductRepository;
import com.notclassic.catalog.infrastructure.SizeRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.Slugs;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;

/** Back-office catégories et collections (EF-38) + données de référence des formulaires. */
@Service
@RequiredArgsConstructor
@Transactional
public class CatalogStructureAdminService {

    private final CategoryRepository categories;
    private final CollectionRepository collections;
    private final ProductRepository products;
    private final ColorRepository colors;
    private final SizeRepository sizes;
    private final GarmentTypeRepository garmentTypes;
    private final AdminCatalogMapper mapper;

    @Transactional(readOnly = true)
    public ReferenceData referenceData() {
        return new ReferenceData(
                categories.findAllByOrderByPositionAscIdAsc().stream().map(mapper::toResponse).toList(),
                colors.findAllByOrderByIdAsc().stream().map(mapper::toRef).toList(),
                sizes.findAllByOrderBySortOrderAscIdAsc().stream().map(mapper::toRef).toList(),
                garmentTypes.findAllByOrderByPositionAscIdAsc().stream().map(mapper::toRef).toList(),
                collections.findAllByOrderByPositionAscIdAsc().stream().map(mapper::toRef).toList());
    }

    // ---------- Types de vêtement ----------

    @Transactional(readOnly = true)
    public List<GarmentTypeResponse> listGarmentTypes() {
        return garmentTypes.findAllByOrderByPositionAscIdAsc().stream().map(mapper::toResponse).toList();
    }

    public GarmentTypeResponse createGarmentType(GarmentTypeRequest req) {
        if (garmentTypes.existsByCode(req.code())) {
            throw ApiException.conflict("catalog.code-taken", "Another garment type already uses this code.");
        }
        GarmentType type = new GarmentType();
        applyGarmentType(type, req);
        return mapper.toResponse(garmentTypes.save(type));
    }

    public GarmentTypeResponse updateGarmentType(Long id, GarmentTypeRequest req) {
        GarmentType type = garmentTypes.findById(id)
                .orElseThrow(() -> ApiException.notFound("catalog.garment-type-not-found", "Garment type not found."));
        if (garmentTypes.existsByCodeAndIdNot(req.code(), id)) {
            throw ApiException.conflict("catalog.code-taken", "Another garment type already uses this code.");
        }
        applyGarmentType(type, req);
        return mapper.toResponse(type);
    }

    /** Refusée (409) si des produits, zones, mockups ou créations l'utilisent : le désactiver plutôt. */
    public void deleteGarmentType(Long id) {
        GarmentType type = garmentTypes.findById(id)
                .orElseThrow(() -> ApiException.notFound("catalog.garment-type-not-found", "Garment type not found."));
        garmentTypes.delete(type);
        garmentTypes.flush();
    }

    private void applyGarmentType(GarmentType type, GarmentTypeRequest req) {
        type.setCode(req.code());
        type.setName(req.name());
        type.setCustomBasePriceMinor(req.customBasePrice());
        if (req.currency() != null) {
            type.setCurrency(req.currency());
        }
        type.setCustomizable(req.customizable());
        type.setPosition(req.position() == null ? 0 : req.position());
        type.setActive(req.active() == null || req.active());
        if (req.colorIds() != null) {
            List<Color> found = colors.findAllById(req.colorIds());
            if (found.size() != new java.util.HashSet<>(req.colorIds()).size()) {
                throw ApiException.unprocessable("catalog.color-not-found", "Unknown color.");
            }
            type.getColors().clear();
            type.getColors().addAll(found);
        }
    }

    // ---------- Catégories ----------

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories() {
        return categories.findAllByOrderByPositionAscIdAsc().stream().map(mapper::toResponse).toList();
    }

    public CategoryResponse createCategory(CategoryRequest req) {
        if (categories.existsBySlug(req.slug())) {
            throw ApiException.conflict("catalog.slug-taken", "Another category already uses this slug.");
        }
        Category category = new Category();
        applyCategory(category, req);
        return mapper.toResponse(categories.save(category));
    }

    public CategoryResponse updateCategory(Long id, CategoryRequest req) {
        Category category = categories.findById(id)
                .orElseThrow(() -> ApiException.notFound("catalog.category-not-found", "Category not found."));
        if (categories.existsBySlugAndIdNot(req.slug(), id)) {
            throw ApiException.conflict("catalog.slug-taken", "Another category already uses this slug.");
        }
        applyCategory(category, req);
        return mapper.toResponse(category);
    }

    /** Refusée (409) tant que des produits y sont rattachés. */
    public void deleteCategory(Long id) {
        Category category = categories.findById(id)
                .orElseThrow(() -> ApiException.notFound("catalog.category-not-found", "Category not found."));
        categories.delete(category);
        categories.flush();
    }

    private static void applyCategory(Category category, CategoryRequest req) {
        category.setSlug(req.slug());
        category.setName(req.name());
        category.setPosition(req.position() == null ? 0 : req.position());
        category.setActive(req.active() == null || req.active());
    }

    // ---------- Collections ----------

    @Transactional(readOnly = true)
    public List<CollectionResponse> listCollections() {
        return collections.findAllByOrderByPositionAscIdAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public CollectionResponse getCollection(Long id) {
        return mapper.toResponse(loadCollection(id));
    }

    public CollectionResponse createCollection(CollectionRequest req) {
        String slug = req.slug() != null ? req.slug() : Slugs.slugify(req.name().get("fr"));
        if (!Slugs.isValid(slug)) {
            throw ApiException.unprocessable("catalog.invalid-slug", "A valid slug could not be derived from the name.");
        }
        if (collections.existsBySlug(slug)) {
            throw ApiException.conflict("catalog.slug-taken", "Another collection already uses this slug.");
        }
        Collection collection = new Collection();
        collection.setSlug(slug);
        applyCollection(collection, req);
        collections.saveAndFlush(collection);
        replaceProducts(collection, req.productIds());
        return mapper.toResponse(collection);
    }

    public CollectionResponse updateCollection(Long id, CollectionRequest req) {
        Collection collection = loadCollection(id);
        if (req.slug() != null && !req.slug().equals(collection.getSlug())) {
            if (collections.existsBySlugAndIdNot(req.slug(), id)) {
                throw ApiException.conflict("catalog.slug-taken", "Another collection already uses this slug.");
            }
            collection.setSlug(req.slug());
        }
        applyCollection(collection, req);
        replaceProducts(collection, req.productIds());
        return mapper.toResponse(collection);
    }

    public void deleteCollection(Long id) {
        collections.delete(loadCollection(id));
        collections.flush();
    }

    private Collection loadCollection(Long id) {
        return collections.findById(id)
                .orElseThrow(() -> ApiException.notFound("catalog.collection-not-found", "Collection not found."));
    }

    private static void applyCollection(Collection collection, CollectionRequest req) {
        if (req.launchDate() != null && req.endDate() != null && req.endDate().isBefore(req.launchDate())) {
            throw ApiException.unprocessable("catalog.invalid-period", "The end date must be after the launch date.");
        }
        collection.setName(req.name());
        collection.setDescription(req.description());
        collection.setType(req.type());
        collection.setLaunchDate(req.launchDate());
        collection.setEndDate(req.endDate());
        collection.setFeatured(req.featured());
        collection.setCoverMediaUrl(req.coverMediaUrl());
        collection.setPosition(req.position() == null ? 0 : req.position());
        collection.setActive(req.active() == null || req.active());
    }

    private void replaceProducts(Collection collection, List<Long> productIds) {
        if (productIds == null) {
            return;
        }
        List<Long> ids = List.copyOf(new LinkedHashSet<>(productIds));
        List<Product> found = products.findAllById(ids);
        if (found.size() != ids.size()) {
            throw ApiException.unprocessable("catalog.product-not-found", "Unknown product in the collection.");
        }
        // Respecte l'ordre demandé par l'admin
        List<Product> ordered = ids.stream()
                .map(id -> found.stream().filter(p -> p.getId().equals(id)).findFirst().orElseThrow()).toList();
        collection.replaceProducts(ordered);
        collections.flush();
    }
}
