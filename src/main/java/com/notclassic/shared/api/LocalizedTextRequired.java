package com.notclassic.shared.api;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Map;
import java.util.Set;

/**
 * Texte traduisible {"fr": "...", "en": "..."} : seules les langues fr/en sont acceptées,
 * le français (langue de référence) est obligatoire et non vide. Null = valide (combiner avec @NotNull si requis).
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = LocalizedTextRequired.Validator.class)
public @interface LocalizedTextRequired {

    String message() default "must contain a non-blank 'fr' value and only 'fr'/'en' keys";

    int maxLength() default 5000;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<LocalizedTextRequired, Map<String, String>> {

        private static final Set<String> LANGUAGES = Set.of("fr", "en");
        private int maxLength;

        @Override
        public void initialize(LocalizedTextRequired annotation) {
            this.maxLength = annotation.maxLength();
        }

        @Override
        public boolean isValid(Map<String, String> value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            String fr = value.get("fr");
            if (fr == null || fr.isBlank()) {
                return false;
            }
            return value.entrySet().stream().allMatch(e -> LANGUAGES.contains(e.getKey())
                    && (e.getValue() == null || e.getValue().length() <= maxLength));
        }
    }
}
