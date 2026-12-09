package com.notclassic.security.config;

import com.notclassic.shared.config.AppProperties;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Rate limiting par IP sur {@code /api/v1/auth/**}, {@code /api/v1/webhooks/**} et {@code POST /api/v1/customizations}
 * (token bucket, en mémoire).
 * Instance unique en V1 ; passer à bucket4j + backend partagé si l'API est répliquée.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PREFIX = "/api/v1/auth/";
    private static final String WEBHOOKS_PREFIX = "/api/v1/webhooks/";
    private static final String FEDAPAY_WEBHOOK = "/api/payments/webhook";
    private static final String CUSTOMIZATIONS = "/api/v1/customizations";
    private static final int MAX_TRACKED_KEYS = 50_000;

    private final AppProperties.RateLimit config;
    private final ProblemDetailSecurityHandlers handlers;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties.RateLimit config, ProblemDetailSecurityHandlers handlers) {
        this.config = config;
        this.handlers = handlers;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String uri = request.getRequestURI();
        boolean studioWrite = "POST".equals(request.getMethod()) && uri.equals(CUSTOMIZATIONS);
        return !(uri.startsWith(AUTH_PREFIX) || uri.startsWith(WEBHOOKS_PREFIX) || uri.equals(FEDAPAY_WEBHOOK) || studioWrite);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String group = uri.startsWith(AUTH_PREFIX) ? "auth"
                : uri.startsWith(WEBHOOKS_PREFIX) || uri.equals(FEDAPAY_WEBHOOK) ? "webhooks" : "studio";
        AppProperties.Bucket limit = switch (group) {
            case "auth" -> config.auth();
            case "webhooks" -> config.webhooks();
            default -> config.studio();
        };
        String key = group + ":" + request.getRemoteAddr();

        if (buckets.size() > MAX_TRACKED_KEYS) {
            buckets.clear(); // garde-fou mémoire : on préfère oublier des compteurs que saturer le tas
        }
        Bucket bucket = buckets.computeIfAbsent(key, k -> newBucket(limit));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            response.setHeader("X-RateLimit-Remaining", String.valueOf(probe.getRemainingTokens()));
            chain.doFilter(request, response);
            return;
        }
        long retryAfter = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        response.setHeader("Retry-After", String.valueOf(retryAfter));
        handlers.write(response, HttpStatus.TOO_MANY_REQUESTS, "rate-limited",
                "Too many requests. Retry later.", request.getRequestURI());
    }

    private static Bucket newBucket(AppProperties.Bucket limit) {
        return Bucket.builder()
                .addLimit(l -> l.capacity(limit.capacity()).refillGreedy(limit.capacity(), limit.refillPeriod()))
                .build();
    }
}
