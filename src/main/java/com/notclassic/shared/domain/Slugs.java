package com.notclassic.shared.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Slugs d'URL : minuscules, chiffres et tirets (même règle que les CHECK SQL). */
public final class Slugs {

    public static final String REGEX = "^[a-z0-9]+(-[a-z0-9]+)*$";
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private Slugs() {
    }

    /** « Mindset Polo — Blanc » → « mindset-polo-blanc ». */
    public static String slugify(String text) {
        if (text == null) {
            return "";
        }
        String normalized = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        String slug = NON_ALNUM.matcher(normalized.toLowerCase(Locale.ROOT)).replaceAll("-");
        return slug.replaceAll("(^-+)|(-+$)", "");
    }

    public static boolean isValid(String slug) {
        return slug != null && slug.matches(REGEX);
    }
}
