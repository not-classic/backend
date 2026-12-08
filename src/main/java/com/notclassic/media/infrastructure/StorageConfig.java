package com.notclassic.media.infrastructure;

import com.notclassic.media.application.MediaStorage;
import com.notclassic.shared.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

@Slf4j
@Configuration
public class StorageConfig {

    @Bean(destroyMethod = "close")
    S3Client s3Client(AppProperties properties) {
        AppProperties.Storage cfg = properties.storage();
        return S3Client.builder()
                .endpointOverride(URI.create(cfg.endpoint()))
                .region(Region.of(cfg.region()))
                .forcePathStyle(true) // requis par MinIO
                .credentialsProvider(cfg.accessKey() == null || cfg.accessKey().isBlank()
                        ? AnonymousCredentialsProvider.create()
                        : StaticCredentialsProvider.create(AwsBasicCredentials.create(cfg.accessKey(), cfg.secretKey())))
                .httpClient(UrlConnectionHttpClient.create())
                .build();
    }

    @Bean
    MediaStorage mediaStorage(S3Client s3Client, AppProperties properties) {
        return new S3MediaStorage(s3Client, properties.storage());
    }

    /** En dev, crée le bucket au démarrage si besoin ; une indisponibilité de MinIO ne bloque pas l'API. */
    @EventListener(ApplicationReadyEvent.class)
    public void ensureBucket(ApplicationReadyEvent event) {
        AppProperties properties = event.getApplicationContext().getBean(AppProperties.class);
        if (!properties.storage().createBucket()) {
            return;
        }
        try {
            event.getApplicationContext().getBean(MediaStorage.class).ensureBucket();
        } catch (RuntimeException e) {
            log.warn("Object storage unavailable at startup ({}); uploads will fail until it is reachable.",
                    e.getMessage());
        }
    }
}
