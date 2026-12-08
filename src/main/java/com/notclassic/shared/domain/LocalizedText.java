package com.notclassic.shared.domain;

import java.util.Locale;
import java.util.Map;

/**
 * Texte traduisible stocké en jsonb {"fr": "...", "en": "..."} (décision n° 4).
 * Résolution : langue demandée, sinon français (langue de référence), sinon première valeur.
 */
public final class LocalizedText {

    public static final String DEFAULT_LANGUAGE = "fr";

    private LocalizedText() {
    }

    public static String resolve(Map<String, String> values, Locale locale) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        String lang = locale == null ? DEFAULT_LANGUAGE : locale.getLanguage();
        String value = values.get(lang);
        if (value != null && !value.isBlank()) {
            return value;
        }
        value = values.get(DEFAULT_LANGUAGE);
        if (value != null && !value.isBlank()) {
            return value;
        }
        return values.values().iterator().next();
    }
}
