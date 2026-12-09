package com.notclassic.security.infrastructure;

import com.notclassic.security.application.IdTokenVerifier;
import com.notclassic.security.config.OAuthProperties;
import com.notclassic.security.domain.UserIdentity.Provider;
import com.notclassic.shared.crypto.Hashing;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Vérification des jetons d'identité par les clés publiques (JWKS) de Google et d'Apple :
 * signature RS256, émetteur, audience = notre identifiant client, expiration, nonce anti-rejeu.
 */
@Component
public class NimbusIdTokenVerifier implements IdTokenVerifier {

    static final String GOOGLE_JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    static final String APPLE_JWKS = "https://appleid.apple.com/auth/keys";
    static final Set<String> GOOGLE_ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");
    static final Set<String> APPLE_ISSUERS = Set.of("https://appleid.apple.com");

    private final Map<Provider, JwtDecoder> decoders = new EnumMap<>(Provider.class);

    @Autowired
    public NimbusIdTokenVerifier(OAuthProperties properties) {
        if (properties.googleEnabled()) {
            decoders.put(Provider.GOOGLE, decoder(GOOGLE_JWKS, GOOGLE_ISSUERS, properties.googleClientId()));
        }
        if (properties.appleEnabled()) {
            decoders.put(Provider.APPLE, decoder(APPLE_JWKS, APPLE_ISSUERS, properties.appleClientId()));
        }
    }

    /** Constructeur de test : décodeurs fournis (clé locale), mêmes validations. */
    NimbusIdTokenVerifier(Map<Provider, JwtDecoder> decoders) {
        this.decoders.putAll(decoders);
    }

    static JwtDecoder decoder(String jwksUri, Set<String> issuers, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri).build();
        decoder.setJwtValidator(validator(issuers, audience));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> validator(Set<String> issuers, String audience) {
        return new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                check(jwt -> jwt.getIssuer() != null && issuers.contains(jwt.getIssuer().toString()), "invalid issuer"),
                check(jwt -> jwt.getAudience() != null && jwt.getAudience().contains(audience), "invalid audience"));
    }

    private static OAuth2TokenValidator<Jwt> check(java.util.function.Predicate<Jwt> rule, String message) {
        return jwt -> rule.test(jwt) ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", message, null));
    }

    @Override
    public VerifiedIdentity verify(Provider provider, String idToken, String nonce) {
        JwtDecoder decoder = decoders.get(provider);
        if (decoder == null) {
            throw new InvalidIdTokenException(provider + " sign-in is not configured");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            throw new InvalidIdTokenException("Invalid " + provider + " token: " + e.getMessage());
        }
        // Nonce : obligatoire s'il a été fourni à l'initialisation (Google le renvoie tel quel, Apple souvent haché)
        if (nonce != null && !nonce.isBlank()) {
            String claim = jwt.getClaimAsString("nonce");
            String hashed = Hashing.sha256Hex(nonce.getBytes(StandardCharsets.UTF_8));
            if (claim == null || !(claim.equals(nonce) || claim.equals(hashed))) {
                throw new InvalidIdTokenException("Nonce mismatch");
            }
        }
        Object verified = jwt.getClaims().get("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verified) || "true".equals(String.valueOf(verified));
        return new VerifiedIdentity(jwt.getSubject(), jwt.getClaimAsString("email"), emailVerified,
                jwt.getClaimAsString("given_name"), jwt.getClaimAsString("family_name"));
    }
}
