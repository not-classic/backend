package com.notclassic.shared.domain;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LocalizedTextTest {

    @Test
    void resolvesRequestedLanguageThenFallsBackToFrench() {
        Map<String, String> name = Map.of("fr", "Veste", "en", "Jacket");
        assertThat(LocalizedText.resolve(name, Locale.ENGLISH)).isEqualTo("Jacket");
        assertThat(LocalizedText.resolve(name, Locale.GERMAN)).isEqualTo("Veste");
        assertThat(LocalizedText.resolve(Map.of("fr", "Veste", "en", " "), Locale.ENGLISH)).isEqualTo("Veste");
        assertThat(LocalizedText.resolve(Map.of("en", "Jacket"), Locale.FRENCH)).isEqualTo("Jacket");
        assertThat(LocalizedText.resolve(Map.of(), Locale.FRENCH)).isNull();
    }
}
