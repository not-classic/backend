package com.notclassic.catalog.api;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogControllerSortTest {

    @Test
    void mapsWhitelistedSortsAndFallsBackToNewest() {
        assertThat(CatalogController.parseSort("price,asc").getOrderFor("basePriceMinor"))
                .extracting(Sort.Order::getDirection).isEqualTo(Sort.Direction.ASC);
        assertThat(CatalogController.parseSort("price,desc").getOrderFor("basePriceMinor"))
                .extracting(Sort.Order::getDirection).isEqualTo(Sort.Direction.DESC);
        assertThat(CatalogController.parseSort("createdAt,desc").getOrderFor("publishedAt")).isNotNull();
        // Colonne arbitraire refusée : retombe sur le tri par nouveauté
        assertThat(CatalogController.parseSort("passwordHash,asc").getOrderFor("passwordHash")).isNull();
        assertThat(CatalogController.parseSort("passwordHash,asc").getOrderFor("publishedAt")).isNotNull();
    }
}
