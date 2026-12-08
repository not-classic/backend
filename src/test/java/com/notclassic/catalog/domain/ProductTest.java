package com.notclassic.catalog.domain;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static com.notclassic.catalog.domain.CatalogFixtures.color;
import static com.notclassic.catalog.domain.CatalogFixtures.image;
import static com.notclassic.catalog.domain.CatalogFixtures.product;
import static com.notclassic.catalog.domain.CatalogFixtures.size;
import static com.notclassic.catalog.domain.CatalogFixtures.variant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    @Test
    void cannotPublishWithoutActiveVariant() {
        Product p = product(1, 15_000);
        assertThatThrownBy(() -> p.changeStatus(ProductStatus.ACTIVE, NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(p.getStatus()).isEqualTo(ProductStatus.DRAFT);

        variant(p, 1, 0).setActive(false);
        assertThatThrownBy(() -> p.changeStatus(ProductStatus.ACTIVE, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void publishingSetsPublishedAtOnce() {
        Product p = product(1, 15_000);
        variant(p, 1, 3);
        p.changeStatus(ProductStatus.ACTIVE, NOW);
        assertThat(p.getPublishedAt()).isEqualTo(NOW);
        p.changeStatus(ProductStatus.ARCHIVED, NOW.plusSeconds(60));
        p.changeStatus(ProductStatus.ACTIVE, NOW.plusSeconds(120));
        assertThat(p.getPublishedAt()).isEqualTo(NOW);
    }

    @Test
    void availabilityRequiresActiveStatusAndFreeStock() {
        Product p = product(1, 15_000);
        ProductVariant v = variant(p, 1, 1);
        assertThat(p.isAvailable()).isFalse(); // brouillon
        p.changeStatus(ProductStatus.ACTIVE, NOW);
        assertThat(p.isAvailable()).isTrue();
        v.reserve(1);
        assertThat(p.isAvailable()).isFalse();
    }

    @Test
    void refusesDuplicateColorSizeVariant() {
        Product p = product(1, 15_000);
        p.addVariant(color(1, "BLACK"), size(1, "M", 30), "A");
        assertThatThrownBy(() -> p.addVariant(color(1, "BLACK"), size(1, "M", 30), "B"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(p.addVariant(color(1, "BLACK"), size(2, "L", 40), "C")).isNotNull();
    }

    @Test
    void picksFrontAsPrimaryAndBackAsHover() {
        Product p = product(1, 15_000);
        p.addMedia(image(MediaView.DETAIL, 0));
        p.addMedia(image(MediaView.BACK, 2));
        p.addMedia(image(MediaView.FRONT, 1));
        assertThat(p.primaryImage()).get().extracting(ProductMedia::getView).isEqualTo(MediaView.FRONT);
        assertThat(p.hoverImage()).get().extracting(ProductMedia::getView).isEqualTo(MediaView.BACK);
    }

    @Test
    void hoverFallsBackToNextImageAndIgnoresVideos() {
        Product p = product(1, 15_000);
        ProductMedia video = image(MediaView.FRONT, 0);
        video.setType(MediaType.VIDEO);
        p.addMedia(video);
        p.addMedia(image(MediaView.LIFESTYLE, 1));
        p.addMedia(image(MediaView.DETAIL, 2));
        assertThat(p.primaryImage()).get().extracting(ProductMedia::getView).isEqualTo(MediaView.LIFESTYLE);
        assertThat(p.hoverImage()).get().extracting(ProductMedia::getView).isEqualTo(MediaView.DETAIL);
        assertThat(product(2, 1).primaryImage()).isEmpty();
    }

    @Test
    void findsVariantsAndMediaById() {
        Product p = product(1, 15_000);
        ProductVariant v = variant(p, 7, 1);
        ProductMedia m = p.addMedia(image(MediaView.FRONT, 0));
        ReflectionTestUtils.setField(m, "id", 9L);
        assertThat(p.findVariant(7L)).containsSame(v);
        assertThat(p.findVariant(8L)).isEmpty();
        assertThat(p.findMedia(9L)).containsSame(m);
        assertThat(m.getProduct()).isSameAs(p);
    }

    @Test
    void collectionKeepsRequestedOrderWithoutRecreatingEntries() {
        Collection c = new Collection();
        ReflectionTestUtils.setField(c, "id", 1L);
        Product a = product(1, 1);
        Product b = product(2, 1);
        Product d = product(3, 1);
        c.replaceProducts(List.of(a, b));
        CollectionProduct entryA = c.getEntries().getFirst();

        c.replaceProducts(List.of(d, a));

        assertThat(c.products()).containsExactly(d, a);
        assertThat(c.getEntries()).contains(entryA); // même ligne, simplement déplacée
        assertThat(entryA.getPosition()).isEqualTo(1);
        c.addProduct(a);
        c.addProduct(b);
        assertThat(c.products()).containsExactly(d, a, b);
        c.removeProduct(d);
        assertThat(c.contains(d)).isFalse();
    }
}
