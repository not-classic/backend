package com.notclassic.catalog.infrastructure;

import com.notclassic.catalog.domain.CollectionProduct;
import com.notclassic.catalog.domain.CollectionType;
import com.notclassic.catalog.domain.Product;
import com.notclassic.catalog.domain.ProductStatus;
import com.notclassic.catalog.domain.ProductVariant;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Filtres du catalogue (EF-07, EF-08), traduits en sous-requêtes EXISTS pour éviter les doublons de jointure. */
public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    public record Filter(
            ProductStatus status,
            String category,
            String collection,
            CollectionType collectionType,
            List<String> colors,
            List<String> sizes,
            Long minPrice,
            Long maxPrice,
            Boolean inStock,
            Boolean exclusive,
            String query
    ) {
    }

    public static Specification<Product> matching(Filter f) {
        return (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (f.status() != null) {
                p.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.category() != null) {
                p.add(cb.equal(root.get("category").get("slug"), f.category()));
            }
            if (f.collection() != null || f.collectionType() != null) {
                Subquery<Long> sq = cq.subquery(Long.class);
                Root<CollectionProduct> cp = sq.from(CollectionProduct.class);
                List<Predicate> sp = new ArrayList<>();
                sp.add(cb.equal(cp.get("product"), root));
                sp.add(cb.isTrue(cp.get("collection").get("active")));
                if (f.collection() != null) {
                    sp.add(cb.equal(cp.get("collection").get("slug"), f.collection()));
                }
                if (f.collectionType() != null) {
                    sp.add(cb.equal(cp.get("collection").get("type"), f.collectionType()));
                }
                p.add(cb.exists(sq.select(cb.literal(1L)).where(sp.toArray(Predicate[]::new))));
            }
            boolean variantFilter = notEmpty(f.colors()) || notEmpty(f.sizes()) || Boolean.TRUE.equals(f.inStock());
            if (variantFilter) {
                Subquery<Long> sq = cq.subquery(Long.class);
                Root<ProductVariant> v = sq.from(ProductVariant.class);
                List<Predicate> sp = new ArrayList<>();
                sp.add(cb.equal(v.get("product"), root));
                sp.add(cb.isTrue(v.get("active")));
                if (notEmpty(f.colors())) {
                    sp.add(v.get("color").get("code").in(f.colors()));
                }
                if (notEmpty(f.sizes())) {
                    sp.add(v.get("size").get("label").in(f.sizes()));
                }
                if (Boolean.TRUE.equals(f.inStock())) {
                    sp.add(cb.gt(cb.diff(v.<Integer>get("stockQuantity"), v.<Integer>get("reservedQuantity")), 0));
                }
                p.add(cb.exists(sq.select(cb.literal(1L)).where(sp.toArray(Predicate[]::new))));
            }
            if (f.minPrice() != null) {
                p.add(cb.ge(root.get("basePriceMinor"), f.minPrice()));
            }
            if (f.maxPrice() != null) {
                p.add(cb.le(root.get("basePriceMinor"), f.maxPrice()));
            }
            if (f.exclusive() != null) {
                p.add(cb.equal(root.get("exclusive"), f.exclusive()));
            }
            if (f.query() != null && !f.query().isBlank()) {
                String like = "%" + f.query().trim().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "") + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("slug")), like),
                        cb.like(cb.lower(cb.function("jsonb_extract_path_text", String.class,
                                root.get("name"), cb.literal("fr"))), like)));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    private static boolean notEmpty(List<String> values) {
        return values != null && !values.isEmpty();
    }
}
