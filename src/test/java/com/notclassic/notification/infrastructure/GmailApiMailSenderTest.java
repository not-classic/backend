package com.notclassic.notification.infrastructure;

import com.notclassic.notification.infrastructure.GmailApiMailSender.Credentials;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GmailApiMailSenderTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
    private static final Credentials CREDENTIALS = new Credentials("client", "client-value", "refresh-value");

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer google = MockRestServiceServer.bindTo(builder).build();
    private GmailApiMailSender sender;

    @BeforeEach
    void createSender() {
        sender = new GmailApiMailSender(builder.build(), CREDENTIALS, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private MimeMessage message() throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom("NOT CLASSIC <shop@example.com>");
        helper.setTo("client@example.com");
        helper.setSubject("Commande confirmée");
        helper.setText("<p>Merci</p>", true);
        return message;
    }

    private void expectToken(String value, long expiresIn) {
        google.expect(requestTo(GmailApiMailSender.TOKEN_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(allOf(containsString("grant_type=refresh_token"), containsString("refresh_token=refresh-value"))))
                .andRespond(withSuccess("{\"access_token\":\"" + value + "\",\"expires_in\":" + expiresIn + "}", MediaType.APPLICATION_JSON));
    }

    @Test
    void sendsTheMessageAndReusesTheAccessToken() throws Exception {
        expectToken("short-lived", 3600);
        google.expect(ExpectedCount.twice(), requestTo(GmailApiMailSender.SEND_URL))
                .andExpect(header("Authorization", "Bearer short-lived"))
                .andExpect(header("Content-Type", "message/rfc822"))
                .andExpect(content().string(allOf(containsString("To: client@example.com"), containsString("<p>Merci</p>"))))
                .andRespond(withSuccess("{\"id\":\"1\"}", MediaType.APPLICATION_JSON));

        sender.send(message());
        sender.send(message());

        google.verify();
    }

    @Test
    void renewsARejectedAccessTokenOnce() throws Exception {
        expectToken("stale", 3600);
        google.expect(requestTo(GmailApiMailSender.SEND_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        expectToken("fresh", 3600);
        google.expect(requestTo(GmailApiMailSender.SEND_URL)).andExpect(header("Authorization", "Bearer fresh"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        sender.send(message());

        google.verify();
    }

    @Test
    void explainsARevokedAuthorizationWithoutLeakingSecrets() {
        google.expect(requestTo(GmailApiMailSender.TOKEN_URL))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("{\"error\":\"invalid_grant\"}").contentType(MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send(message())).isInstanceOf(MailAuthenticationException.class)
                .hasMessageContaining("gmail-authorize").hasMessageNotContaining("refresh-value").hasMessageNotContaining("client-value");
        assertThat(CREDENTIALS).hasToString("Credentials[***]");
    }

    @Test
    void reportsARefusedMessage() {
        expectToken("token", 3600);
        google.expect(requestTo(GmailApiMailSender.SEND_URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> sender.send(message())).isInstanceOf(MailSendException.class).hasMessageContaining("429");
    }

    @Test
    void replacesSmtpOnlyWhenConfigured() {
        ApplicationContextRunner context = new ApplicationContextRunner()
                .withUserConfiguration(GmailConfig.class)
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withBean(Clock.class, () -> Clock.offset(Clock.systemUTC(), Duration.ZERO))
                .withPropertyValues("spring.mail.host=localhost");

        context.run(c -> assertThat(c.getBean(JavaMailSender.class)).isNotInstanceOf(GmailApiMailSender.class));
        context.withPropertyValues("notclassic.mail.gmail.client-id=a", "notclassic.mail.gmail.client-secret=b", "notclassic.mail.gmail.refresh-token=c")
                .run(c -> assertThat(c).getBean(JavaMailSender.class).isInstanceOf(GmailApiMailSender.class));
        context.withPropertyValues("notclassic.mail.gmail.refresh-token=c").run(c -> assertThat(c).hasFailed());
    }
}
