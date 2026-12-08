package com.notclassic.shared.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SlugsTest {

    @Test
    void slugifiesAccentsPunctuationAndSpaces() {
        assertThat(Slugs.slugify("Mindset Polo — Blanc")).isEqualTo("mindset-polo-blanc");
        assertThat(Slugs.slugify("  Éditions Limitées !! ")).isEqualTo("editions-limitees");
        assertThat(Slugs.slugify("Hoodies & sweats")).isEqualTo("hoodies-sweats");
        assertThat(Slugs.slugify(null)).isEmpty();
    }

    @Test
    void validatesSlugs() {
        assertThat(Slugs.isValid("ouaga-nights")).isTrue();
        assertThat(Slugs.isValid("Ouaga")).isFalse();
        assertThat(Slugs.isValid("-x")).isFalse();
        assertThat(Slugs.isValid("")).isFalse();
    }
}
