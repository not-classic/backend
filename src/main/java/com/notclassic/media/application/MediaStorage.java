package com.notclassic.media.application;

import java.util.Optional;

/**
 * Port de stockage des médias. Implémentation : PostgreSQL (table media_file).
 * Les autres modules ne manipulent que les URL publiques renvoyées par {@link #put}.
 */
public interface MediaStorage {

    /** Préfixe des URL publiques (relatives : servies par l'API derrière le même domaine que le front). */
    String PUBLIC_PATH = "/api/v1/media/";

    /** Enregistre le média et retourne son URL publique. */
    String put(NewMedia media);

    Optional<StoredMedia> get(String key);

    /** Empreinte SHA-256 seule, sans lire le contenu (réponses 304). */
    Optional<String> sha256(String key);

    void delete(String key);

    record NewMedia(String key, String folder, String contentType, byte[] content, Integer width, Integer height) {
    }

    record StoredMedia(String contentType, byte[] content, String sha256) {
    }

    /** Stockage indisponible : l'adaptateur ne laisse pas fuir ses exceptions techniques. */
    class StorageUnavailableException extends RuntimeException {
        public StorageUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
