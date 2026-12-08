package com.notclassic.security.application;

import com.notclassic.security.domain.Role;
import com.notclassic.shared.config.AppProperties;
import com.notclassic.shared.crypto.TokenGenerator;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "dGVzdC1vbmx5LXNlY3JldC1ub3QtY2xhc3NpYy10aGluay1kaWZmZXJlbnQtd2Vhci1kaWZm";
    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    private static AppProperties props(String secret) {
        return new AppProperties(
                new AppProperties.Jwt(secret, Duration.ofMinutes(15), Duration.ofDays(30), "notclassic"),
                new AppProperties.Cors(List.of()),
                new AppProperties.RateLimit(new AppProperties.Bucket(10, Duration.ofMinutes(1)),
                        new AppProperties.Bucket(10, Duration.ofMinutes(1))),
                new AppProperties.Storage("http://localhost:9000", null, null, null, "b", "http://localhost:9000/b", false));
    }

    private static JwtService at(Instant instant) {
        return new JwtService(props(SECRET), Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    void issuesAndParsesAccessToken() {
        String token = at(NOW).issueAccessToken(42L, "malick@notclassic.com", Role.ADMIN);

        AuthenticatedUser user = at(NOW.plusSeconds(60)).parse(token).orElseThrow();

        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.email()).isEqualTo("malick@notclassic.com");
        assertThat(user.role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void rejectsExpiredToken() {
        String token = at(NOW).issueAccessToken(1L, "a@b.c", Role.CUSTOMER);
        assertThat(at(NOW.plus(Duration.ofMinutes(16))).parse(token)).isEmpty();
    }

    @Test
    void rejectsTamperedOrForeignToken() {
        String token = at(NOW).issueAccessToken(1L, "a@b.c", Role.CUSTOMER);
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("A") ? "BB" : "AA");
        assertThat(at(NOW).parse(tampered)).isEmpty();
        assertThat(at(NOW).parse("not-a-jwt")).isEmpty();

        String otherSecret = "YW5vdGhlci1zZWNyZXQtdGhhdC1pcy1sb25nLWVub3VnaC1mb3ItaHMyNTYtc2lnbmluZw==";
        String foreign = new JwtService(props(otherSecret), Clock.fixed(NOW, ZoneOffset.UTC))
                .issueAccessToken(1L, "a@b.c", Role.ADMIN);
        assertThat(at(NOW).parse(foreign)).isEmpty();
    }

    @Test
    void refusesShortSecret() {
        assertThatThrownBy(() -> new JwtService(props("c2hvcnQ="), Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void opaqueTokensAreRandomAndHashedDeterministically() {
        String a = TokenGenerator.newToken();
        String b = TokenGenerator.newToken();
        assertThat(a).isNotEqualTo(b).hasSize(43);
        assertThat(TokenGenerator.sha256Hex(a)).hasSize(64).isEqualTo(TokenGenerator.sha256Hex(a));
    }
}
