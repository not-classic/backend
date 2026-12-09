package com.notclassic.security;

import com.notclassic.security.application.IdTokenVerifier;
import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.Role;
import com.notclassic.security.domain.UserIdentity.Provider;
import com.notclassic.security.infrastructure.AppUserRepository;
import com.notclassic.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Connexion Google / Apple de bout en bout. Le vérificateur de jetons est remplacé par un double qui lit
 * « sub|email|verified » (la cryptographie est couverte par NimbusIdTokenVerifierTest).
 */
@AutoConfigureMockMvc
@Import(OAuthLoginIT.FakeVerifierConfig.class)
class OAuthLoginIT extends AbstractIntegrationTest {

    @TestConfiguration
    static class FakeVerifierConfig {
        @Bean
        @Primary
        IdTokenVerifier fakeVerifier() {
            return (provider, idToken, nonce) -> {
                String[] parts = idToken.split("\\|");
                if (parts.length != 3) {
                    throw new IdTokenVerifier.InvalidIdTokenException("malformed");
                }
                return new IdTokenVerifier.VerifiedIdentity(parts[0], parts[1], Boolean.parseBoolean(parts[2]), "Awa", "Ouédraogo");
            };
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    AppUserRepository users;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void firstSignInCreatesAPasswordlessCustomerAndNextOnesReuseIt() throws Exception {
        String email = "awa-" + UUID.randomUUID() + "@gmail.com";
        String sub = "g-" + UUID.randomUUID();
        signIn("google", sub + "|" + email + "|true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.firstName").value("Awa"))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));
        signIn("google", sub + "|" + email + "|true").andExpect(status().isOk());

        AppUser user = users.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(user.getPasswordHash()).isNull();
        assertThat(jdbc.queryForObject("select count(*) from user_identity where subject = ?", Integer.class, sub)).isEqualTo(1);

        // Aucun mot de passe n'ouvre ce compte
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"anything-123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void linksAnExistingCustomerByVerifiedEmailButNeverAStaffAccount() throws Exception {
        String customerEmail = "client-" + UUID.randomUUID() + "@test.bf";
        users.save(AppUser.newCustomer(customerEmail, "$2a$12$hash"));
        signIn("apple", "a-" + UUID.randomUUID() + "|" + customerEmail + "|true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(customerEmail));

        String adminEmail = "staff-" + UUID.randomUUID() + "@notclassic.local";
        AppUser admin = AppUser.newCustomer(adminEmail, "$2a$12$hash");
        ReflectionTestUtils.setField(admin, "role", Role.ADMIN);
        users.save(admin);
        signIn("google", "g-" + UUID.randomUUID() + "|" + adminEmail + "|true")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.staff-password-required"));
    }

    @Test
    void rejectsUnverifiedEmailsInvalidTokensAndUnknownProviders() throws Exception {
        signIn("google", "g-x|someone@gmail.com|false")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.email-not-verified"));
        signIn("google", "garbage")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.invalid-id-token"));
        signIn("facebook", "a|b|true").andExpect(status().isNotFound());
        assertThat(Provider.values()).containsExactly(Provider.GOOGLE, Provider.APPLE);
    }

    @Test
    void providersAndProfile() throws Exception {
        // Aucun identifiant configuré en test : les deux fournisseurs sont désactivés
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").doesNotExist())
                .andExpect(jsonPath("$.apple").doesNotExist());
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        String token = com.jayway.jsonpath.JsonPath.read(signIn("google", "g-" + UUID.randomUUID() + "|me-" + UUID.randomUUID() + "@gmail.com|true")
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    private ResultActions signIn(String provider, String idToken) throws Exception {
        return mvc.perform(post("/api/v1/auth/oauth/" + provider).contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"" + idToken + "\",\"nonce\":\"n\"}"));
    }
}
