package com.notclassic.security.infrastructure;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.notclassic.security.application.IdTokenVerifier.InvalidIdTokenException;
import com.notclassic.security.application.IdTokenVerifier.VerifiedIdentity;
import com.notclassic.security.domain.UserIdentity.Provider;
import com.notclassic.shared.crypto.Hashing;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Jetons signés par une clé RSA locale, validés avec les mêmes règles que les jetons Google / Apple. */
class NimbusIdTokenVerifierTest {

    static final String GOOGLE_CLIENT = "123-notclassic.apps.googleusercontent.com";
    static final String APPLE_CLIENT = "com.notclassic.web";
    static RSAKey key;
    static RSAKey otherKey;
    static NimbusIdTokenVerifier verifier;

    @BeforeAll
    static void setUp() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("k1").generate();
        otherKey = new RSAKeyGenerator(2048).keyID("k2").generate();
        NimbusJwtDecoder google = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
        google.setJwtValidator(NimbusIdTokenVerifier.validator(NimbusIdTokenVerifier.GOOGLE_ISSUERS, GOOGLE_CLIENT));
        NimbusJwtDecoder apple = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
        apple.setJwtValidator(NimbusIdTokenVerifier.validator(NimbusIdTokenVerifier.APPLE_ISSUERS, APPLE_CLIENT));
        verifier = new NimbusIdTokenVerifier(Map.of(Provider.GOOGLE, google, Provider.APPLE, apple));
    }

    static String token(RSAKey signer, String issuer, String audience, Instant exp, Map<String, Object> extra) throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(issuer).audience(audience).subject("sub-123")
                .issueTime(Date.from(Instant.now())).expirationTime(Date.from(exp))
                .claim("email", "malick@gmail.com");
        extra.forEach(claims::claim);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signer.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(signer));
        return jwt.serialize();
    }

    static Instant inOneHour() {
        return Instant.now().plusSeconds(3600);
    }

    @Test
    void acceptsAValidGoogleTokenWithItsNonce() throws Exception {
        String t = token(key, "https://accounts.google.com", GOOGLE_CLIENT, inOneHour(),
                Map.of("email_verified", true, "given_name", "Malick", "nonce", "n-42"));
        VerifiedIdentity id = verifier.verify(Provider.GOOGLE, t, "n-42");
        assertThat(id.subject()).isEqualTo("sub-123");
        assertThat(id.email()).isEqualTo("malick@gmail.com");
        assertThat(id.emailVerified()).isTrue();
        assertThat(id.givenName()).isEqualTo("Malick");
    }

    @Test
    void acceptsAppleTokensWithStringFlagsAndHashedNonce() throws Exception {
        String hashed = Hashing.sha256Hex("raw-nonce".getBytes(StandardCharsets.UTF_8));
        String t = token(key, "https://appleid.apple.com", APPLE_CLIENT, inOneHour(),
                Map.of("email_verified", "true", "nonce", hashed));
        assertThat(verifier.verify(Provider.APPLE, t, "raw-nonce").emailVerified()).isTrue();
    }

    @Test
    void rejectsForgedExpiredForeignOrReplayedTokens() throws Exception {
        Map<String, Object> ok = Map.of("email_verified", true, "nonce", "n");
        // Signé par une autre clé
        assertInvalid(Provider.GOOGLE, token(otherKey, "https://accounts.google.com", GOOGLE_CLIENT, inOneHour(), ok), "n");
        // Émis pour une autre application
        assertInvalid(Provider.GOOGLE, token(key, "https://accounts.google.com", "someone-else", inOneHour(), ok), "n");
        // Mauvais émetteur (jeton Apple présenté comme Google)
        assertInvalid(Provider.GOOGLE, token(key, "https://appleid.apple.com", GOOGLE_CLIENT, inOneHour(), ok), "n");
        // Expiré (au-delà de la tolérance d'horloge de 60 s)
        assertInvalid(Provider.GOOGLE, token(key, "https://accounts.google.com", GOOGLE_CLIENT, Instant.now().minusSeconds(600), ok), "n");
        // Nonce différent : rejeu d'un jeton capturé
        assertInvalid(Provider.GOOGLE, token(key, "https://accounts.google.com", GOOGLE_CLIENT, inOneHour(), ok), "other");
        assertInvalid(Provider.GOOGLE, "not.a.jwt", null);
    }

    @Test
    void refusesUnconfiguredProviders() {
        NimbusIdTokenVerifier none = new NimbusIdTokenVerifier(new com.notclassic.security.config.OAuthProperties(null, "", null));
        assertThatThrownBy(() -> none.verify(Provider.GOOGLE, "x", null))
                .isInstanceOf(InvalidIdTokenException.class).hasMessageContaining("not configured");
    }

    private static void assertInvalid(Provider provider, String token, String nonce) {
        assertThatThrownBy(() -> verifier.verify(provider, token, nonce)).isInstanceOf(InvalidIdTokenException.class);
    }
}
