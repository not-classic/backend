package com.notclassic.catalog.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Getter
@Setter
@Entity
@Table(name = "product")
@NoArgsConstructor
public class Product extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(lombok.AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 160)
    private String slug;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> description;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> composition;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fabric_details")
    private Map<String, String> fabricDetails;

    @Column(name = "base_price_minor", nullable = false)
    private long basePriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency = CurrencyCode.XOF.name();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter(lombok.AccessLevel.NONE)
    private ProductStatus status = ProductStatus.DRAFT;

    @Column(nullable = false)
    private boolean exclusive;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "garment_type_id", nullable = false)
    private GarmentType garmentType;

    @Column(name = "published_at")
    @Setter(lombok.AccessLevel.NONE)
    private Instant publishedAt;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Setter(lombok.AccessLevel.NONE)
    private List<ProductVariant> variants = new ArrayList<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position, id")
    @Setter(lombok.AccessLevel.NONE)
    private List<ProductMedia> media = new ArrayList<>();

    public Money basePrice() {
        return Money.of(basePriceMinor, currencyCode());
    }

    public CurrencyCode currencyCode() {
        return CurrencyCode.valueOf(currency);
    }

    /** Disponible = publié et au moins une variante active avec du stock libre. */
    public boolean isAvailable() {
        return status == ProductStatus.ACTIVE && variants.stream().anyMatch(ProductVariant::isAvailable);
    }

    /**
     * Change le statut. Publier exige au moins une variante active (sinon le produit serait invendable).
     * @throws IllegalStateException si la publication est impossible
     */
    public void changeStatus(ProductStatus newStatus, Instant now) {
        if (newStatus == ProductStatus.ACTIVE) {
            if (variants.stream().noneMatch(ProductVariant::isActive)) {
                throw new IllegalStateException("A product needs at least one active variant to be published");
            }
            if (publishedAt == null) {
                publishedAt = now;
            }
        }
        this.status = newStatus;
    }

    public ProductVariant addVariant(Color color, Size size, String sku) {
        boolean duplicate = variants.stream().anyMatch(v ->
                v.getColor().getId().equals(color.getId()) && v.getSize().getId().equals(size.getId()));
        if (duplicate) {
            throw new IllegalArgumentException("A variant already exists for this color and size");
        }
        ProductVariant variant = new ProductVariant(this, color, size, sku);
        variants.add(variant);
        return variant;
    }

    public Optional<ProductVariant> findVariant(Long variantId) {
        return variants.stream().filter(v -> v.getId() != null && v.getId().equals(variantId)).findFirst();
    }

    public ProductMedia addMedia(ProductMedia item) {
        item.attachTo(this);
        media.add(item);
        return item;
    }

    public Optional<ProductMedia> findMedia(Long mediaId) {
        return media.stream().filter(m -> m.getId() != null && m.getId().equals(mediaId)).findFirst();
    }

    /** Visuel principal (vue FRONT en priorité), puis visuel de survol (BACK, sinon le suivant). */
    public Optional<ProductMedia> primaryImage() {
        return sortedImages().stream()
                .min(Comparator.comparing((ProductMedia m) -> m.getView() != MediaView.FRONT));
    }

    public Optional<ProductMedia> hoverImage() {
        ProductMedia primary = primaryImage().orElse(null);
        List<ProductMedia> others = sortedImages().stream().filter(m -> m != primary).toList();
        return others.stream().filter(m -> m.getView() == MediaView.BACK).findFirst()
                .or(() -> others.stream().findFirst());
    }

    private List<ProductMedia> sortedImages() {
        return media.stream().filter(m -> m.getType() == MediaType.IMAGE)
                .sorted(Comparator.comparingInt(ProductMedia::getPosition)).toList();
    }
}
