package com.notclassic.support;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Tests sur les VRAIES données de démo (db/demo : V2 catalogue, V4.1 Studio), appliquées sur une base dédiée
 * (les migrations de démo s'intercalent entre celles du schéma). Conteneur singleton partagé par ces classes.
 * Ces tests ne doivent rien modifier qui fausserait les autres (créations Studio uniquement).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.flyway.locations=classpath:db/migration,classpath:db/demo")
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractDemoIntegrationTest {

    @ServiceConnection
    @SuppressWarnings("resource")
    protected static final PostgreSQLContainer<?> DEMO_DB = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            DEMO_DB.start();
        }
    }
}
