package com.notclassic.media.api;

import com.notclassic.media.application.MediaService;
import com.notclassic.media.application.MediaStorage;
import com.notclassic.media.application.MediaStorage.StoredMedia;
import com.notclassic.shared.api.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

import java.time.Duration;

/**
 * Diffusion publique des médias stockés dans PostgreSQL.
 * Contenu immuable (clé unique) : cache d'un an, ETag = SHA-256, 304 sans relire les octets.
 * Retourner une {@link Resource} active la prise en charge des requêtes Range (206), requise par les vidéos.
 */
@Tag(name = "Media")
@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
public class MediaController {

    private static final CacheControl IMMUTABLE = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private final MediaStorage storage;

    @Operation(summary = "Serve a stored image or video")
    @GetMapping("/{key:.+}")
    public ResponseEntity<Resource> get(@PathVariable String key, WebRequest request) {
        if (!key.matches(MediaService.KEY_REGEX)) {
            throw notFound();
        }
        String etag = '"' + storage.sha256(key).orElseThrow(MediaController::notFound) + '"';
        if (request.checkNotModified(etag)) {
            return ResponseEntity.status(304).eTag(etag).cacheControl(IMMUTABLE).build();
        }
        StoredMedia media = storage.get(key).orElseThrow(MediaController::notFound);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(media.contentType()))
                .cacheControl(IMMUTABLE)
                .eTag(etag)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(key).build().toString())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .body(new ByteArrayResource(media.content()));
    }

    private static ApiException notFound() {
        return ApiException.notFound("media.not-found", "Media not found.");
    }
}
