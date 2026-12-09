package com.notclassic.studio.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PlacementBoundsTest {

    @Test
    void containedDesignTouchesZoneOnItsLimitingDimension() {
        // Design très large (4:1) dans une zone carrée : pleine largeur, quart de hauteur
        double[] half = PlacementBounds.halfExtents(4, 1, 1, 0);
        assertThat(half[0]).isCloseTo(0.5, within(1e-9));
        assertThat(half[1]).isCloseTo(0.125, within(1e-9));
        // Design carré dans une zone deux fois plus haute que large : pleine largeur, demi-hauteur
        half = PlacementBounds.halfExtents(1, 0.5, 1, 0);
        assertThat(half[0]).isCloseTo(0.5, within(1e-9));
        assertThat(half[1]).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void centredDesignAtFullScaleFitsExactly() {
        assertThat(PlacementBounds.fitsInZone(1.67, 1.2, 1, 0, 0, 0)).isTrue();
        assertThat(PlacementBounds.fitsInZone(0.3, 0.8, 1, 0, 0, 0)).isTrue();
    }

    @Test
    void offsetsMustKeepTheDesignInside() {
        // Échelle 0,5 d'un design carré dans une zone carrée : demi-taille 0,25 → décalage max 0,25
        assertThat(PlacementBounds.fitsInZone(1, 1, 0.5, 0.25, -0.25, 0)).isTrue();
        assertThat(PlacementBounds.fitsInZone(1, 1, 0.5, 0.26, 0, 0)).isFalse();
        assertThat(PlacementBounds.fitsInZone(1, 1, 0.5, 0, -0.3, 0)).isFalse();
    }

    @Test
    void rotationEnlargesTheBoundingBox() {
        // Carré plein cadre tourné de 45° : déborde ; réduit d'un facteur √2, il rentre
        assertThat(PlacementBounds.fitsInZone(1, 1, 1, 0, 0, 45)).isFalse();
        assertThat(PlacementBounds.fitsInZone(1, 1, 1 / Math.sqrt(2), 0, 0, 45)).isTrue();
        // 90° sur une zone non carrée : la boîte change de proportions
        assertThat(PlacementBounds.fitsInZone(2, 2, 1, 0, 0, 90)).isFalse();
        assertThat(PlacementBounds.fitsInZone(2, 2, 0.5, 0, 0, 90)).isTrue();
        assertThat(PlacementBounds.fitsInZone(2, 2, 0.5, 0, 0, -90)).isTrue();
    }

    @Test
    void rejectsInvalidScalesAndAspects() {
        assertThat(PlacementBounds.fitsInZone(1, 1, 0, 0, 0, 0)).isFalse();
        assertThat(PlacementBounds.fitsInZone(1, 1, 1.01, 0, 0, 0)).isFalse();
        assertThat(PlacementBounds.fitsInZone(0, 1, 0.5, 0, 0, 0)).isFalse();
        assertThat(PlacementBounds.fitsInZone(1, Double.NaN, 0.5, 0, 0, 0)).isFalse();
    }
}
