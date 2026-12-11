package com.notclassic.content.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.content.domain.SiteSetting;
import com.notclassic.content.infrastructure.SiteSettingRepository;
import com.notclassic.shared.api.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Paramètres du site (site_setting) : API publique du module content pour les autres modules
 * (lien WhatsApp, paiement à la livraison, taux de change…). Seules les clés existantes sont modifiables.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettingsService {

    public static final String WHATSAPP_INVITE_URL = "whatsapp.invite.url";

    private static final Pattern WHATSAPP = Pattern.compile("^https://chat\\.whatsapp\\.com/[A-Za-z0-9_-]{8,}$");
    private static final Pattern URL_OR_PATH = Pattern.compile("^(https?://\\S+|/\\S*)?$");
    private static final Pattern CODE = Pattern.compile("^[A-Z_]{2,40}$");
    private static final int MAX_LENGTH = 4000;

    private final SiteSettingRepository repository;
    private final ObjectMapper objectMapper;

    public record Setting(String key, String value, String description, boolean publicValue) {
    }

    public Optional<String> find(String key) {
        return repository.findById(key).map(SiteSetting::getValue);
    }

    public String get(String key) {
        return find(key).orElseThrow(() -> ApiException.notFound("settings.not-found", "Unknown setting " + key + "."));
    }

    /** Liste « A,B,C » (villes, pays) ; vide si absente. */
    public List<String> getList(String key) {
        return find(key).map(v -> java.util.Arrays.stream(v.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList())
                .orElse(List.of());
    }

    public BigDecimal getDecimal(String key, BigDecimal defaultValue) {
        return find(key).filter(SettingsService::isPositiveDecimal).map(BigDecimal::new).orElse(defaultValue);
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        return find(key).map(Boolean::parseBoolean).orElse(defaultValue);
    }

    /** Valeur JSON {"fr": "...", "en": "..."} stockée dans un paramètre texte. */
    public Map<String, String> getLocalized(String key) {
        return find(key).filter(v -> !v.isBlank()).map(this::parseLocalized).orElse(Map.of());
    }

    public Map<String, String> publicSettings() {
        Map<String, String> result = new LinkedHashMap<>();
        repository.findAllByPublicValueTrueOrderByKeyAsc().forEach(s -> result.put(s.getKey(), s.getValue()));
        return result;
    }

    public List<Setting> list() {
        return repository.findAllByOrderByKeyAsc().stream().map(SettingsService::toSetting).toList();
    }

    public Setting getSetting(String key) {
        return repository.findById(key).map(SettingsService::toSetting)
                .orElseThrow(() -> ApiException.notFound("settings.not-found", "Unknown setting " + key + "."));
    }

    @Transactional
    public Setting update(String key, String value) {
        SiteSetting setting = repository.findById(key)
                .orElseThrow(() -> ApiException.notFound("settings.not-found", "Unknown setting " + key + "."));
        String normalized = value == null ? "" : value.trim();
        validate(key, normalized);
        setting.setValue(normalized);
        return toSetting(setting);
    }

    /** Règles par famille de clés : une valeur invalide ne doit jamais casser le site ni le tunnel d'achat. */
    void validate(String key, String value) {
        if (value.length() > MAX_LENGTH) {
            throw invalid(key, "too long");
        }
        if (key.equals(WHATSAPP_INVITE_URL)) {
            require(WHATSAPP.matcher(value).matches(), key, "must be a https://chat.whatsapp.com/... invite link");
        } else if (key.endsWith(".enabled")) {
            require(value.equals("true") || value.equals("false"), key, "must be true or false");
        } else if (key.endsWith(".email")) {
            require(value.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"), key, "must be an e-mail address");
        } else if (key.equals("payment.transfer.number") || key.equals("contact.phone")) {
            require(value.matches("^\\+?[0-9 ]{8,20}$"), key, "must be a phone number such as +226 64 28 72 23");
        } else if (key.endsWith(".hours")) {
            require(value.matches("^\\d{1,3}$") && Integer.parseInt(value) >= 1, key, "must be an integer >= 1");
        } else if (key.equals("payment.mobile-money.methods")) {
            require(value.matches("^(ORANGE_MONEY|MOOV_MONEY|WAVE)(,(ORANGE_MONEY|MOOV_MONEY|WAVE))*$"), key,
                    "must list ORANGE_MONEY, MOOV_MONEY and/or WAVE separated by commas");
        } else if (key.equals("contact.country")) {
            require(value.matches("^[A-Z]{2}$"), key, "must be an ISO country code such as BF");
        } else if (key.endsWith(".countries")) {
            require(value.matches("^[A-Z]{2}(,[A-Z]{2})*$"), key, "must be ISO country codes separated by commas");
        } else if (key.startsWith("currency.rate.")) {
            require(isPositiveDecimal(value), key, "must be a positive number");
        } else if (key.endsWith(".minutes")) {
            require(value.matches("^\\d{1,3}$") && Integer.parseInt(value) >= 5, key, "must be an integer >= 5");
        } else if (key.endsWith(".url") || key.endsWith("_url")) {
            require(URL_OR_PATH.matcher(value).matches(), key, "must be an http(s) URL or an absolute path");
        } else if (key.startsWith("currency.") || key.endsWith(".mode") || key.endsWith(".type")) {
            require(CODE.matcher(value).matches(), key, "must be an upper-case code");
        } else if (key.startsWith("home.") && !value.isEmpty()) {
            Map<String, String> localized = parseLocalized(value);
            require(localized.get("fr") != null && !localized.get("fr").isBlank(), key, "needs a non-blank 'fr' value");
        }
    }

    private Map<String, String> parseLocalized(String value) {
        try {
            return objectMapper.readValue(value, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw ApiException.unprocessable("settings.invalid-value", "Expected JSON {\"fr\": \"...\", \"en\": \"...\"}.");
        }
    }

    private static boolean isPositiveDecimal(String value) {
        try {
            return new BigDecimal(value).signum() > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static void require(boolean condition, String key, String reason) {
        if (!condition) {
            throw invalid(key, reason);
        }
    }

    private static ApiException invalid(String key, String reason) {
        return ApiException.unprocessable("settings.invalid-value", "Invalid value for " + key + ": " + reason + ".");
    }

    private static Setting toSetting(SiteSetting s) {
        return new Setting(s.getKey(), s.getValue(), s.getDescription(), s.isPublicValue());
    }
}
