package com.notclassic;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * NOT CLASSIC — THINK DIFFERENT. WEAR DIFFERENT.
 * Monolithe modulaire : un package par module métier (voir CLAUDE.md).
 */
// Pas d'utilisateur en mémoire : l'authentification passe par AuthService + JWT
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@EnableScheduling
@EnableAsync
public class NotClassicApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotClassicApplication.class, args);
    }
}
