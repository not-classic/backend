package com.notclassic.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/** Propriétés applicatives {@code notclassic.*}, validées au démarrage. */
@Validated
@ConfigurationProperties(prefix = "notclassic")
public record AppProperties(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Cors cors,
        @Valid @NotNull RateLimit rateLimit
) {

    public record Jwt(
            @NotBlank(message = "notclassic.jwt.secret (JWT_SECRET) is required") String secret,
            @NotNull Duration accessTokenTtl,
            @NotNull Duration refreshTokenTtl,
            @NotBlank String issuer
    ) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record RateLimit(@Valid @NotNull Bucket auth, @Valid @NotNull Bucket webhooks, @Valid @NotNull Bucket studio) {
    }

    public record Bucket(@Positive int capacity, @NotNull Duration refillPeriod) {
    }
}
