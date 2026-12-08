package com.notclassic.catalog.domain;

import com.notclassic.shared.domain.Money;
import org.junit.jupiter.api.Test;

import static com.notclassic.catalog.domain.CatalogFixtures.product;
import static com.notclassic.catalog.domain.CatalogFixtures.variant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductVariantTest {

    @Test
    void effectivePriceUsesOverrideWhenPresent() {
        Product p = product(1, 25_000);
        ProductVariant v = variant(p, 1, 5);
        assertThat(v.effectivePrice()).isEqualTo(Money.xof(25_000));
        v.setPriceOverrideMinor(28_000L);
        assertThat(v.effectivePrice()).isEqualTo(Money.xof(28_000));
    }

    @Test
    void stockLevelFollowsAvailableQuantityAndThreshold() {
        ProductVariant v = variant(product(1, 100), 1, 10);
        assertThat(v.stockLevel()).isEqualTo(StockLevel.IN_STOCK);
        v.reserve(7);
        assertThat(v.availableQuantity()).isEqualTo(3);
        assertThat(v.stockLevel()).isEqualTo(StockLevel.LOW_STOCK);
        v.reserve(3);
        assertThat(v.stockLevel()).isEqualTo(StockLevel.SOLD_OUT);
        assertThat(v.isAvailable()).isFalse();
    }

    @Test
    void inactiveVariantIsSoldOut() {
        ProductVariant v = variant(product(1, 100), 1, 10);
        v.setActive(false);
        assertThat(v.isAvailable()).isFalse();
        assertThat(v.stockLevel()).isEqualTo(StockLevel.SOLD_OUT);
        assertThatThrownBy(() -> v.reserve(1)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reservationLifecycle() {
        ProductVariant v = variant(product(1, 100), 1, 5);
        v.reserve(2);
        assertThatThrownBy(() -> v.reserve(4)).isInstanceOf(IllegalStateException.class);
        v.commitReservation(2);
        assertThat(v.getStockQuantity()).isEqualTo(3);
        assertThat(v.getReservedQuantity()).isZero();
        v.reserve(1);
        v.release(1);
        assertThat(v.getReservedQuantity()).isZero();
        assertThatThrownBy(() -> v.commitReservation(1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> v.reserve(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void adjustStockReturnsDeltaAndProtectsReservations() {
        ProductVariant v = variant(product(1, 100), 1, 5);
        assertThat(v.adjustStockTo(9)).isEqualTo(4);
        v.reserve(3);
        assertThatThrownBy(() -> v.adjustStockTo(2)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> v.adjustStockTo(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(v.adjustStockTo(3)).isEqualTo(-6);
    }
}
