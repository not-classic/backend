package com.notclassic.notification.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Clock;

/** Remplace le SMTP par l'API Gmail dès que GMAIL_REFRESH_TOKEN est défini ; sinon la configuration spring.mail s'applique. */
@Configuration
@Conditional(GmailConfig.Enabled.class)
public class GmailConfig {

    private static final Logger log = LoggerFactory.getLogger(GmailConfig.class);

    static class Enabled implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("notclassic.mail.gmail.refresh-token"));
        }
    }

    @Bean
    JavaMailSender gmailMailSender(RestClient.Builder http, Clock clock,
                                   @Value("${notclassic.mail.gmail.client-id:}") String clientId,
                                   @Value("${notclassic.mail.gmail.client-secret:}") String clientSecret,
                                   @Value("${notclassic.mail.gmail.refresh-token}") String refreshToken) {
        log.info("E-mails are sent through the Gmail API");
        return new GmailApiMailSender(http.build(),
                new GmailApiMailSender.Credentials(clientId.trim(), clientSecret.trim(), refreshToken.trim()), clock);
    }
}
