package com.notclassic.catalog.application;

import com.notclassic.catalog.api.AdminCatalogMapper;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.MediaRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductRequest;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductResponse;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.ProductSummary;
import com.notclassic.catalog.api.dto.AdminCatalogDtos.VariantRequest;
import com.notclassic.catalog.domain.Collection;
import com.notclassic.catalog.domain.CollectionProduct;
import com.notclassic.catalog.domain.Color;
import com.notclassic.catalog.domain.MediaType;
import com.notclassic.catalog.domain.MediaView;
import com.notclassic.catalog.domain.Product;
import com.notclassic.catalog.domain.ProductMedia;
import com.notclassic.catalog.domain.ProductStatus;
import com.notclassic.catalog.domain.ProductVariant;
import com.notclassic.catalog.domain.Size;
import com.notclassic.catalog.domain.StockMovement;
import com.notclassic.catalog.domain.StockReason;
import com.notclassic.catalog.infrastructure.CategoryRepository;
import com.notclassic.catalog.infrastructure.CollectionRepository;
import com.notclassic.catalog.infrastructure.ColorRepository;
import com.notclassic.catalog.infrastructure.GarmentTypeRepository;
import com.notclassic.catalog.infrastructure.ProductRepository;
import com.notclassic.catalog.infrastructure.ProductSpecifications;
import com.notclassic.catalog.infrastructure.SizeRepository;
import com.notclassic.catalog.infrastructure.StockMovementRepository;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.PageResponse;
import com.notclassic.shared.domain.Slugs;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Back-office produits, variantes, médias et stock (EF-36, EF-38, EF-40). */
@Service
@RequiredArgsConstructor
@Transactional
public class ProductAdminService {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final GarmentTypeRepository garmentTypes;
    private final CollectionRepository collections;
    private final ColorRepository colors;
    private final SizeRepository sizes;
    private final StockMovementRepository stockMovements;
    private final AdminCatalogMapper mapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> list(ProductStatus status, String query, Pageable pageable) {
        var filter = new ProductSpecifications.Filter(status, null, null, null, null, null, null, null, null, null, query);
        return PageResponse.of(products.findAll(ProductSpecifications.matching(filter), pageable), mapper::toSummary);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return toResponse(load(id));
    }

    public ProductResponse create(ProductRequest req) {
        String slug = req.slug() != null ? req.slug() : Slugs.slugify(req.name().get("fr"));
        if (!Slugs.isValid(slug)) {
            throw ApiException.unprocessable("catalog.invalid-slug", "A valid slug could not be derived from the name.");
        }
        if (products.existsBySlug(slug)) {
            throw ApiException.conflict("catalog.slug-taken", "Another product already uses this slug.");
        }
        Product product = new Product();
        product.setSlug(slug);
        apply(product, req);
        products.saveAndFlush(product);
        syncCollections(product, req.collectionIds());
        return toResponse(product);
    }

    public ProductResponse update(Long id, ProductRequest req) {
        Product product = load(id);
        if (req.slug() != null && !req.slug().equals(product.getSlug())) {
            if (products.existsBySlugAndIdNot(req.slug(), id)) {
                throw ApiException.conflict("catalog.slug-taken", "Another product already uses this slug.");
            }
            product.setSlug(req.slug());
        }
        apply(product, req);
        syncCollections(product, req.collectionIds());
        return toResponse(product);
    }

    public ProductResponse changeStatus(Long id, ProductStatus status) {
        Product product = load(id);
        try {
            product.changeStatus(status, clock.instant());
        } catch (IllegalStateException e) {
            throw ApiException.unprocessable("catalog.product-not-publishable", e.getMessage());
        }
        return toResponse(product);
    }

    /** Suppression définitive ; refusée (409) si le produit figure déjà dans une commande — l'archiver alors. */
    public void delete(Long id) {
        Product product = load(id);
        collections.findEntriesByProductId(id).forEach(cp -> cp.getCollection().removeProduct(product));
        products.delete(product);
        products.flush();
    }

    // ---------- Variantes ----------

    public ProductResponse addVariant(Long productId, VariantRequest req) {
        Product product = load(productId);
        Color color = color(req.colorId());
        Size size = size(req.sizeId());
        String sku = req.sku() != null ? req.sku() : generateSku(product, color, size);
        ProductVariant variant;
        try {
            variant = product.addVariant(color, size, sku);
        } catch (IllegalArgumentException e) {
            throw ApiException.conflict("catalog.variant-duplicate", e.getMessage());
        }
        applyVariant(variant, req);
        products.flush();
        int initial = variant.adjustStockTo(req.stockQuantity());
        if (initial != 0) {
            stockMovements.save(new StockMovement(variant, initial, StockReason.INITIAL, null, CurrentUser.idOrNull(), null));
        }
        return toResponse(product);
    }

    public ProductResponse updateVariant(Long productId, Long variantId, VariantRequest req) {
        Product product = load(productId);
        ProductVariant variant = product.findVariant(variantId)
                .orElseThrow(() -> ApiException.notFound("catalog.variant-not-found", "Variant not found."));
        if (!variant.getColor().getId().equals(req.colorId()) || !variant.getSize().getId().equals(req.sizeId())) {
            throw ApiException.unprocessable("catalog.variant-immutable",
                    "Color and size of a variant cannot change; create a new variant instead.");
        }
        if (req.sku() != null) {
            variant.setSku(req.sku());
        }
        applyVariant(variant, req);
        int delta;
        try {
            delta = variant.adjustStockTo(req.stockQuantity());
        } catch (IllegalStateException e) {
            throw ApiException.conflict("catalog.stock-below-reserved", e.getMessage());
        }
        if (delta != 0) {
            stockMovements.save(new StockMovement(variant, delta, StockReason.ADJUSTMENT, null, CurrentUser.idOrNull(), null));
        }
        return toResponse(product);
    }

    public ProductResponse deleteVariant(Long productId, Long variantId) {
        Product product = load(productId);
        ProductVariant variant = product.findVariant(variantId)
                .orElseThrow(() -> ApiException.notFound("catalog.variant-not-found", "Variant not found."));
        product.getVariants().remove(variant);
        products.flush();
        return toResponse(product);
    }

    // ---------- Médias ----------

    public ProductResponse addMedia(Long productId, MediaRequest req) {
        Product product = load(productId);
        ProductMedia media = new ProductMedia();
        applyMedia(media, req, product.getMedia().size());
        product.addMedia(media);
        products.flush();
        return toResponse(product);
    }

    public ProductResponse updateMedia(Long productId, Long mediaId, MediaRequest req) {
        Product product = load(productId);
        ProductMedia media = product.findMedia(mediaId)
                .orElseThrow(() -> ApiException.notFound("catalog.media-not-found", "Media not found."));
        applyMedia(media, req, media.getPosition());
        return toResponse(product);
    }

    public ProductResponse deleteMedia(Long productId, Long mediaId) {
        Product product = load(productId);
        ProductMedia media = product.findMedia(mediaId)
                .orElseThrow(() -> ApiException.notFound("catalog.media-not-found", "Media not found."));
        product.getMedia().remove(media);
        products.flush();
        return toResponse(product);
    }

    // ---------- Interne ----------

    private Product load(Long id) {
        return products.findById(id)
                .orElseThrow(() -> ApiException.notFound("catalog.product-not-found", "Product not found."));
    }

    private void apply(Product product, ProductRequest req) {
        product.setName(req.name());
        product.setDescription(req.description());
        product.setComposition(req.composition());
        product.setFabricDetails(req.fabricDetails());
        product.setBasePriceMinor(req.basePrice());
        if (req.currency() != null) {
            product.setCurrency(req.currency());
        }
        product.setExclusive(req.exclusive());
        product.setCategory(categories.findById(req.categoryId())
                .orElseThrow(() -> ApiException.unprocessable("catalog.category-not-found", "Unknown category.")));
        product.setGarmentType(garmentTypes.findById(req.garmentTypeId())
                .orElseThrow(() -> ApiException.unprocessable("catalog.garment-type-not-found", "Unknown garment type.")));
    }

    private void syncCollections(Product product, List<Long> collectionIds) {
        if (collectionIds == null) {
            return;
        }
        Set<Long> wanted = new HashSet<>(collectionIds);
        for (CollectionProduct entry : collections.findEntriesByProductId(product.getId())) {
            if (!wanted.remove(entry.getCollection().getId())) {
                entry.getCollection().removeProduct(product);
            }
        }
        for (Long id : wanted) {
            Collection c = collections.findById(id)
                    .orElseThrow(() -> ApiException.unprocessable("catalog.collection-not-found", "Unknown collection " + id + "."));
            c.addProduct(product);
        }
        collections.flush();
    }

    private void applyVariant(ProductVariant variant, VariantRequest req) {
        variant.setPriceOverrideMinor(req.priceOverride());
        if (req.lowStockThreshold() != null) {
            variant.setLowStockThreshold(req.lowStockThreshold());
        }
        if (req.active() != null) {
            variant.setActive(req.active());
        }
    }

    private void applyMedia(ProductMedia media, MediaRequest req, int defaultPosition) {
        media.setUrl(req.url());
        media.setType(req.type() == null ? MediaType.IMAGE : req.type());
        media.setView(req.view() == null ? MediaView.FRONT : req.view());
        media.setPosition(req.position() == null ? defaultPosition : req.position());
        media.setAltText(req.altText());
        media.setColor(req.colorId() == null ? null : color(req.colorId()));
        media.setWidth(req.width());
        media.setHeight(req.height());
    }

    private Color color(Long id) {
        return colors.findById(id).orElseThrow(() -> ApiException.unprocessable("catalog.color-not-found", "Unknown color."));
    }

    private Size size(Long id) {
        return sizes.findById(id).orElseThrow(() -> ApiException.unprocessable("catalog.size-not-found", "Unknown size."));
    }

    /** NC-{TYPE}-{produit}-{COULEUR}-{TAILLE}, ex. NC-POLO-12-WHITE-M. */
    static String generateSku(Product product, Color color, Size size) {
        String sku = String.join("-", "NC", product.getGarmentType().getCode(), String.valueOf(product.getId()),
                color.getCode(), size.getLabel()).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
        return sku.length() > 64 ? sku.substring(0, 64) : sku;
    }

    private ProductResponse toResponse(Product product) {
        List<Long> collectionIds = collections.findEntriesByProductId(product.getId()).stream()
                .map(cp -> cp.getCollection().getId()).toList();
        return mapper.toResponse(product, collectionIds);
    }
}
