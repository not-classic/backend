package com.notclassic.payment.infrastructure.fedapay;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class FedaPaySignatureTest {

    private static final String SECRET = "whsec_test";
    private static final String BODY = "{\"name\":\"transaction.approved\",\"entity\":{\"id\":4321}}";
    private final Instant now = Instant.parse("2026-12-09T12:00:00Z");

    private String header(long t, String body) {
        return "t=" + t + ",s=" + FedaPaySignature.hmacHex(SECRET, t + "." + body);
    }

    @Test
    void acceptsTheTimestampedFedaPayFormat() {
        assertThat(FedaPaySignature.isValid(header(now.getEpochSecond(), BODY), BODY, SECRET, now)).isTrue();
        assertThat(FedaPaySignature.isValid(header(now.getEpochSecond() - 60, BODY), BODY, SECRET, now)).isTrue();
    }

    @Test
    void rejectsTamperingWrongSecretAndReplays() {
        assertThat(FedaPaySignature.isValid(header(now.getEpochSecond(), BODY), BODY.replace("4321", "9999"), SECRET, now)).isFalse();
        assertThat(FedaPaySignature.isValid(header(now.getEpochSecond(), BODY), BODY, "other", now)).isFalse();
        assertThat(FedaPaySignature.isValid(header(now.getEpochSecond() - 3600, BODY), BODY, SECRET, now)).isFalse();
        assertThat(FedaPaySignature.isValid(null, BODY, SECRET, now)).isFalse();
        assertThat(FedaPaySignature.isValid("t=abc,s=00", BODY, SECRET, now)).isFalse();
    }

    @Test
    void acceptsAPlainHmacOfTheBody() {
        assertThat(FedaPaySignature.isValid(FedaPaySignature.hmacHex(SECRET, BODY), BODY, SECRET, now)).isTrue();
        assertThat(FedaPaySignature.isValid(FedaPaySignature.hmacHex(SECRET, BODY).toUpperCase(), BODY, SECRET, now)).isTrue();
        assertThat(FedaPaySignature.isValid(FedaPaySignature.hmacHex(SECRET, "x"), BODY, SECRET, now)).isFalse();
    }
}
