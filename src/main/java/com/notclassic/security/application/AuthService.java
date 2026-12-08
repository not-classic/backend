package com.notclassic.security.application;

import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.RefreshToken;
import com.notclassic.security.infrastructure.AppUserRepository;
import com.notclassic.security.infrastructure.RefreshTokenRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.config.AppProperties;
import com.notclassic.shared.crypto.TokenGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Inscription, connexion et rotation des refresh tokens.
 * Réutilisation d'un refresh token déjà révoqué = vol présumé : toute la famille de l'utilisateur est révoquée.
 */
@Slf4j
@Service
public class AuthService {

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Duration refreshTokenTtl;
    private final Clock clock;
    /** Hash factice pour égaliser le temps de réponse quand l'e-mail est inconnu. */
    private final String dummyHash;

    public AuthService(AppUserRepository users,
                       RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AppProperties properties,
                       Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenTtl = properties.jwt().refreshTokenTtl();
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    @Transactional
    public AuthResult register(RegisterCommand command) {
        String email = AppUser.normalizeEmail(command.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("auth.email-taken", "An account already exists for this e-mail.");
        }
        AppUser user = AppUser.newCustomer(email, passwordEncoder.encode(command.password()));
        user.setFirstName(command.firstName());
        user.setLastName(command.lastName());
        user.setPhone(command.phone());
        if (command.locale() != null) {
            user.setLocale(command.locale());
        }
        user.grantMarketingConsent(command.marketingConsent(), clock.instant());
        users.save(user);
        return issueTokens(user);
    }

    @Transactional
    public AuthResult login(String email, String password) {
        AppUser user = users.findByEmailIgnoreCase(AppUser.normalizeEmail(email)).orElse(null);
        String hash = user == null ? dummyHash : user.getPasswordHash();
        boolean matches = passwordEncoder.matches(password, hash);
        if (user == null || !matches || !user.canLogIn()) {
            throw ApiException.unauthorized("auth.invalid-credentials", "Invalid e-mail or password.");
        }
        user.setLastLoginAt(clock.instant());
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        RefreshToken token = refreshTokens.findByTokenHashForUpdate(TokenGenerator.sha256Hex(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        if (token.isRevoked()) {
            log.warn("Refresh token reuse detected for user {}", token.getUser().getId());
            refreshTokens.revokeAllForUser(token.getUser().getId(), now);
            throw invalidRefreshToken();
        }
        if (!token.isActive(now) || !token.getUser().canLogIn()) {
            throw invalidRefreshToken();
        }
        token.revoke(now);
        return issueTokens(token.getUser());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHashForUpdate(TokenGenerator.sha256Hex(rawRefreshToken))
                .ifPresent(t -> t.revoke(clock.instant()));
    }

    /** Purge quotidienne des refresh tokens expirés depuis plus de 7 jours. */
    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void purgeExpiredRefreshTokens() {
        int deleted = refreshTokens.deleteExpiredBefore(clock.instant().minus(Duration.ofDays(7)));
        log.info("Purged {} expired refresh tokens", deleted);
    }

    private AuthResult issueTokens(AppUser user) {
        String raw = TokenGenerator.newToken();
        refreshTokens.save(new RefreshToken(user, TokenGenerator.sha256Hex(raw), clock.instant().plus(refreshTokenTtl)));
        String access = jwtService.issueAccessToken(user.getId(), user.getEmail(), user.getRole());
        return new AuthResult(access, raw, jwtService.accessTokenTtl().toSeconds(), user);
    }

    private static ApiException invalidRefreshToken() {
        return ApiException.unauthorized("auth.invalid-refresh-token", "Refresh token is invalid or expired.");
    }

    public record RegisterCommand(String email, String password, String firstName, String lastName,
                                  String phone, String locale, boolean marketingConsent) {
    }

    public record AuthResult(String accessToken, String refreshToken, long expiresInSeconds, AppUser user) {
    }
}
