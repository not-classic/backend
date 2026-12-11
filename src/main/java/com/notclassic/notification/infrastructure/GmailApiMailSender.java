package com.notclassic.notification.infrastructure;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.mail.internet.MimeMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.Instant;

/**
 * Envoi par l'API Gmail (HTTPS) au lieu du SMTP, dont les ports sont bloqués par certains hébergeurs (Render gratuit).
 * Les messages sont construits exactement comme pour le SMTP ; seul le transport change. L'autorisation OAuth
 * (scripts/gmail-authorize.mjs) se limite au droit d'ENVOYER : l'application ne peut pas lire la boîte.
 */
public class GmailApiMailSender extends JavaMailSenderImpl {

    static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    static final String SEND_URL = "https://gmail.googleapis.com/upload/gmail/v1/users/me/messages/send?uploadType=media";
    private static final long EXPIRY_MARGIN_SECONDS = 60;

    /** Identifiants OAuth ; toString masqué pour ne jamais fuiter dans un journal. */
    public record Credentials(String clientId, String clientSecret, String refreshToken) {
        public Credentials {
            if (!StringUtils.hasText(clientId) || !StringUtils.hasText(clientSecret) || !StringUtils.hasText(refreshToken)) {
                throw new IllegalStateException("GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET and GMAIL_REFRESH_TOKEN must be set together");
            }
        }

        @Override
        public String toString() {
            return "Credentials[***]";
        }
    }

    record TokenResponse(@JsonProperty("access_token") String accessToken, @JsonProperty("expires_in") long expiresIn) {
    }

    private record AccessToken(String value, Instant expiresAt) {
    }

    private final RestClient http;
    private final Credentials credentials;
    private final Clock clock;
    private AccessToken token;

    public GmailApiMailSender(RestClient http, Credentials credentials, Clock clock) {
        this.http = http;
        this.credentials = credentials;
        this.clock = clock;
    }

    @Override
    protected void doSend(MimeMessage[] mimeMessages, Object[] originalMessages) {
        for (MimeMessage message : mimeMessages) {
            byte[] raw = serialize(message);
            try {
                post(raw, accessToken(false));
            } catch (RestClientResponseException e) {
                if (!e.getStatusCode().isSameCodeAs(HttpStatus.UNAUTHORIZED)) {
                    throw refused(e);
                }
                // Jeton révoqué ou expiré plus tôt que prévu : un seul nouvel essai avec un jeton neuf
                retry(raw);
            } catch (RestClientException e) {
                throw new MailSendException("Gmail API unreachable", e);
            }
        }
    }

    /** Appelé par Spring pour tester la connexion : obtenir un jeton suffit, aucun e-mail n'est envoyé. */
    @Override
    public void testConnection() {
        accessToken(true);
    }

    private void retry(byte[] raw) {
        try {
            post(raw, accessToken(true));
        } catch (RestClientResponseException e) {
            throw refused(e);
        } catch (RestClientException e) {
            throw new MailSendException("Gmail API unreachable", e);
        }
    }

    private void post(byte[] raw, String accessToken) {
        http.post().uri(SEND_URL)
                .headers(h -> h.setBearerAuth(accessToken))
                .contentType(MediaType.parseMediaType("message/rfc822"))
                .body(raw)
                .retrieve().toBodilessEntity();
    }

    private synchronized String accessToken(boolean renew) {
        Instant now = clock.instant();
        if (!renew && token != null && now.isBefore(token.expiresAt())) {
            return token.value();
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("client_id", credentials.clientId());
        form.add("client_secret", credentials.clientSecret());
        form.add("refresh_token", credentials.refreshToken());
        TokenResponse response;
        try {
            response = http.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().body(TokenResponse.class);
        } catch (RestClientResponseException e) {
            // Corps de réponse volontairement omis ; cause la plus fréquente : autorisation expirée ou révoquée
            throw new MailAuthenticationException("Google refused the Gmail authorization (HTTP " + e.getStatusCode().value()
                    + "): run scripts/gmail-authorize.mjs again");
        } catch (RestClientException e) {
            throw new MailSendException("Google authorization server unreachable", e);
        }
        if (response == null || !StringUtils.hasText(response.accessToken())) {
            throw new MailAuthenticationException("Google returned no access token");
        }
        token = new AccessToken(response.accessToken(), now.plusSeconds(Math.max(0, response.expiresIn() - EXPIRY_MARGIN_SECONDS)));
        return token.value();
    }

    private static MailSendException refused(RestClientResponseException e) {
        return new MailSendException("Gmail API refused the message (HTTP " + e.getStatusCode().value() + ")");
    }

    private static byte[] serialize(MimeMessage message) {
        try {
            message.saveChanges();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            message.writeTo(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new MailSendException("The e-mail could not be built", e);
        }
    }
}
