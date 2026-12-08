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
        @Valid @NotNull RateLimit rateLimit,
        @Valid @NotNull Storage storage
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

    public record RateLimit(@Valid @NotNull Bucket auth, @Valid @NotNull Bucket webhooks) {
    }

    public record Bucket(@Positive int capacity, @NotNull Duration refillPeriod) {
    }

    public record Storage(
            @NotBlank String endpoint,
            String region,
            String accessKey,
            String secretKey,
            @NotBlank String bucket,
            @NotBlank String publicBaseUrl,
            boolean createBucket
    ) {
        public Storage {
            region = region == null || region.isBlank() ? "us-east-1" : region;
        }
    }
}
