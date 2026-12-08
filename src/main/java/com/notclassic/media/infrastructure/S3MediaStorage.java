package com.notclassic.media.infrastructure;

import com.notclassic.media.application.MediaStorage;
import com.notclassic.shared.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

/** Implémentation S3 (AWS S3 managé en prod, MinIO en dev). */
@Slf4j
public class S3MediaStorage implements MediaStorage {

    /** Médias immuables (clé unique par upload) : cache long côté navigateur et CDN. */
    private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Client s3;
    private final String bucket;
    private final String publicBaseUrl;

    public S3MediaStorage(S3Client s3, AppProperties.Storage config) {
        this.s3 = s3;
        this.bucket = config.bucket();
        this.publicBaseUrl = config.publicBaseUrl().replaceAll("/+$", "");
    }

    @Override
    public String put(String key, byte[] content, String contentType) {
        try {
            s3.putObject(b -> b.bucket(bucket).key(key).contentType(contentType).cacheControl(CACHE_CONTROL),
                    RequestBody.fromBytes(content));
        } catch (SdkException e) {
            throw new StorageUnavailableException("Object storage rejected or did not answer the upload", e);
        }
        return publicBaseUrl + "/" + key;
    }

    @Override
    public void delete(String key) {
        s3.deleteObject(b -> b.bucket(bucket).key(key));
    }

    @Override
    public void ensureBucket() {
        try {
            s3.headBucket(b -> b.bucket(bucket));
        } catch (NoSuchBucketException e) {
            try {
                s3.createBucket(b -> b.bucket(bucket));
                log.info("Created S3 bucket {}", bucket);
            } catch (BucketAlreadyOwnedByYouException ignored) {
                // créé entre-temps par une autre instance
            }
        }
    }
}
