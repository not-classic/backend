package com.notclassic.shared.domain;

import java.text.Normalizer;
import java.util.Locale;

/** Normalisation des libellés saisis (villes…) pour les comparer sans casse, accents ni tirets. */
public final class Texts {

    private Texts() {
    }

    public static String normalizeKey(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[\\s-]+", " ");
    }
}