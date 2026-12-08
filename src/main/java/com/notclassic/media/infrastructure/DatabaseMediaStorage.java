package com.notclassic.media.infrastructure;

import com.notclassic.media.application.MediaStorage;
import com.notclassic.media.domain.MediaFile;
import com.notclassic.shared.crypto.Hashing;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Médias stockés dans PostgreSQL (bytea). Un fichier écrit n'est jamais modifié : sa clé est unique. */
@Component
@RequiredArgsConstructor
public class DatabaseMediaStorage implements MediaStorage {

    private final MediaFileRepository files;

    @Override
    @Transactional
    public String put(NewMedia media) {
        try {
            files.save(new MediaFile(media.key(), media.folder(), media.contentType(), media.content(),
                    Hashing.sha256Hex(media.content()), media.width(), media.height()));
        } catch (DataAccessException e) {
            throw new StorageUnavailableException("The media could not be saved in the database", e);
        }
        return PUBLIC_PATH + media.key();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredMedia> get(String key) {
        return files.findByStorageKey(key).map(f -> new StoredMedia(f.getContentType(), f.getData(), f.getSha256()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> sha256(String key) {
        return files.findSha256ByStorageKey(key);
    }

    @Override
    @Transactional
    public void delete(String key) {
        files.deleteByStorageKey(key);
    }
}
