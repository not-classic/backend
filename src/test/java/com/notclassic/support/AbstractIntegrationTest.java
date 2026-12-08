package com.notclassic.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Base des tests d'intégration : PostgreSQL 16 réel via Testcontainers, schéma appliqué par Flyway.
 * Conteneur singleton (démarré une fois pour toute la JVM, arrêté par Ryuk) : pas de @Container, qui arrêterait
 * le conteneur à la fin de chaque classe alors que Spring réutilise le contexte en cache (ancien port).
 * Ignorés (et non en échec) si Docker n'est pas disponible sur le poste ; toujours exécutés en CI.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    @SuppressWarnings("resource")
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            POSTGRES.start();
        }
    }
}
