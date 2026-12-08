package com.notclassic.catalog.domain;

import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

/** Entités catalogue en mémoire pour les tests unitaires (identifiants posés par réflexion). */
public final class CatalogFixtures {

    private CatalogFixtures() {
    }

    public static Color color(long id, String code) {
        Color c = new Color();
        ReflectionTestUtils.setField(c, "id", id);
        c.setCode(code);
        c.setName(Map.of("fr", code));
        c.setHexCode("#111111");
        return c;
    }

    public static Size size(long id, String label, int order) {
        Size s = new Size();
        ReflectionTestUtils.setField(s, "id", id);
        s.setLabel(label);
        s.setSortOrder(order);
        return s;
    }

    public static Product product(long id, long basePrice) {
        Product p = new Product();
        ReflectionTestUtils.setField(p, "id", id);
        p.setSlug("product-" + id);
        p.setName(Map.of("fr", "Produit " + id));
        p.setBasePriceMinor(basePrice);
        return p;
    }

    public static ProductVariant variant(Product product, long id, int stock) {
        ProductVariant v = product.addVariant(color(id, "C" + id), size(id, "S" + id, (int) id), "SKU-" + id);
        ReflectionTestUtils.setField(v, "id", id);
        v.adjustStockTo(stock);
        return v;
    }

    public static ProductMedia image(MediaView view, int position) {
        ProductMedia m = new ProductMedia();
        m.setUrl("/img/" + view + "-" + position + ".webp");
        m.setView(view);
        m.setPosition(position);
        return m;
    }
}
