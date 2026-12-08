package com.notclassic.media.infrastructure;

import com.notclassic.media.domain.MediaFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    Optional<MediaFile> findByStorageKey(String storageKey);

    /** Métadonnées seules (sans charger le contenu) : sert l'ETag pour répondre 304 sans lire les octets. */
    @Query("select m.sha256 from MediaFile m where m.storageKey = :storageKey")
    Optional<String> findSha256ByStorageKey(String storageKey);

    @Modifying
    @Query("delete from MediaFile m where m.storageKey = :storageKey")
    int deleteByStorageKey(String storageKey);
}
