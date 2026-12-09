package com.notclassic.events.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Contenu du QR code d'un billet : {@code NCT1:<code>:<signature>}, signature = HMAC-SHA256(clé, code) tronquée à
 * 128 bits. La signature n'est jamais stockée : elle est recalculée, donc une fuite de la base ne permet pas de
 * fabriquer de QR codes. Clé : notclassic.tickets.signing-secret (variable TICKET_SIGNING_SECRET, obligatoire en prod).
 */
@Component
public class TicketSigner {

    private static final String PREFIX = "NCT1";
    private static final Pattern CODE = Pattern.compile("^NCT-[A-Z0-9]{4}-[A-Z0-9]{4}$");
    private static final String DEV_SECRET = "dev-only-ticket-signing-secret-not-for-production";

    private final byte[] secret;

    public TicketSigner(@Value("${notclassic.tickets.signing-secret:}") String secret) {
        this.secret = (secret == null || secret.isBlank() ? DEV_SECRET : secret).getBytes(StandardCharsets.UTF_8);
    }

    public String payload(String code) {
        return PREFIX + ":" + code + ":" + signature(code);
    }

    /** Résultat de lecture d'un QR code ou d'une saisie. */
    public record Parsed(String code, boolean signed, boolean authentic) {
    }

    /**
     * Accepte un contenu de QR code (signé) ou un identifiant saisi à la main (non signé : l'authenticité repose
     * alors sur l'existence du code en base et sur le contrôle d'identité du titulaire).
     */
    public Optional<Parsed> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String value = input.trim();
        String upper = value.toUpperCase(java.util.Locale.ROOT);
        if (CODE.matcher(upper).matches()) {
            return Optional.of(new Parsed(upper, false, false));
        }
        String[] parts = value.split(":");
        if (parts.length != 3 || !PREFIX.equals(parts[0]) || !CODE.matcher(parts[1]).matches()) {
            return Optional.empty();
        }
        boolean authentic = MessageDigest.isEqual(signature(parts[1]).getBytes(StandardCharsets.US_ASCII),
                parts[2].getBytes(StandardCharsets.US_ASCII));
        return Optional.of(new Parsed(parts[1], true, authentic));
    }

    private String signature(String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] digest = mac.doFinal(code.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(digest, 16));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }
}
