package com.notclassic.payment.infrastructure.fedapay;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Signature HMAC SHA-256 des webhooks FedaPay (en-tête {@code X-FedaPay-Signature}).
 * Format FedaPay : {@code t=<horodatage>,s=<hmac hex de "t.corps">} — l'horodatage, signé, empêche le rejeu d'une
 * ancienne notification (tolérance 5 min). Un HMAC hexadécimal du corps seul est aussi accepté.
 */
public final class FedaPaySignature {

    static final Duration TOLERANCE = Duration.ofMinutes(5);

    private FedaPaySignature() {
    }

    public static boolean isValid(String header, String body, String secret, Instant now) {
        if (header == null || header.isBlank() || secret == null || secret.isBlank() || body == null) {
            return false;
        }
        String timestamp = null;
        String signature = null;
        for (String part : header.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && kv[0].equals("t")) {
                timestamp = kv[1];
            } else if (kv.length == 2 && (kv[0].equals("s") || kv[0].equals("v1"))) {
                signature = kv[1];
            }
        }
        if (timestamp == null || signature == null) {
            // HMAC du corps seul
            return equals(hmacHex(secret, body), header.trim());
        }
        try {
            Instant signedAt = Instant.ofEpochSecond(Long.parseLong(timestamp));
            if (Duration.between(signedAt, now).abs().compareTo(TOLERANCE) > 0) {
                return false;
            }
        } catch (NumberFormatException e) {
            return false;
        }
        return equals(hmacHex(secret, timestamp + "." + body), signature);
    }

    public static String hmacHex(String secret, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }

    private static boolean equals(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                actual.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }
}
