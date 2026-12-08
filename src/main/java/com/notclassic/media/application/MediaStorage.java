package com.notclassic.media.application;

/** Port de stockage objet (S3 / MinIO). Les autres modules ne manipulent que des URL publiques. */
public interface MediaStorage {

    /** Enregistre le contenu sous {@code key} et retourne son URL publique. */
    String put(String key, byte[] content, String contentType);

    void delete(String key);

    /** Crée le bucket s'il n'existe pas (dev / tests). */
    void ensureBucket();
}
