package com.notclassic.media.application;

import com.notclassic.shared.api.ApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;

/**
 * Upload de médias (EF-38) : le type est déterminé par les octets du fichier (signature),
 * jamais par le nom ni par le Content-Type envoyé. Stockage dans PostgreSQL ; clé unique → URL immuable, cacheable à vie.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaService {

    public static final long MAX_BYTES = 10L * 1024 * 1024;
    /** Modèles 3D GLB : plus lourds par nature (maillage + textures). */
    public static final long MAX_MODEL_BYTES = 25L * 1024 * 1024;

    /** Clé publique d'un média : {uuid}.{ext} (même règle que la contrainte SQL chk_media_file_key). */
    public static final String KEY_REGEX = "^[0-9a-f-]{36}\\.(jpg|png|webp|avif|mp4|glb)$";

    private final MediaStorage storage;

    /** Usage du média (rangement et statistiques) ; PREVIEWS = aperçus du Custom Studio (Sprint 2). */
    public enum Folder {
        PRODUCTS, COLLECTIONS, CONTENT, DESIGNS, MOCKUPS, PREVIEWS, MODELS
    }

    public record Upload(String key, String url, String contentType, long size, Integer width, Integer height) {
    }

    public Upload upload(byte[] content, Folder folder) {
        if (content == null || content.length == 0) {
            throw ApiException.unprocessable("media.empty", "The file is empty.");
        }
        if (content.length > MAX_MODEL_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "media.too-large", "The file exceeds 25 MB.");
        }
        DetectedType type = DetectedType.detect(content);
        if (type == null) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "media.unsupported-type",
                    "Only JPEG, PNG, WebP, AVIF images, MP4 videos and GLB 3D models are accepted.");
        }
        if (type != DetectedType.GLB && content.length > MAX_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "media.too-large", "The file exceeds 10 MB.");
        }
        String key = UUID.randomUUID() + "." + type.extension;
        Integer width = null;
        Integer height = null;
        if (type == DetectedType.JPEG || type == DetectedType.PNG) {
            try {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(content));
                if (image == null) {
                    throw ApiException.unprocessable("media.corrupted", "The image could not be read.");
                }
                width = image.getWidth();
                height = image.getHeight();
            } catch (IOException e) {
                throw ApiException.unprocessable("media.corrupted", "The image could not be read.");
            }
        }
        String url;
        try {
            url = storage.put(new MediaStorage.NewMedia(key, folder.name(), type.contentType, content, width, height));
        } catch (MediaStorage.StorageUnavailableException e) {
            log.error("Media upload failed: {}", e.getMessage(), e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "media.storage-unavailable",
                    "The media could not be saved. Try again later or add the media by URL.");
        }
        return new Upload(key, url, type.contentType, content.length, width, height);
    }

    enum DetectedType {
        JPEG("image/jpeg", "jpg"),
        PNG("image/png", "png"),
        WEBP("image/webp", "webp"),
        AVIF("image/avif", "avif"),
        MP4("video/mp4", "mp4"),
        GLB("model/gltf-binary", "glb");

        final String contentType;
        final String extension;

        DetectedType(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }

        static DetectedType detect(byte[] b) {
            if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
                return JPEG;
            }
            if (startsWith(b, 0, "glTF".getBytes())) {
                return GLB;
            }
            if (startsWith(b, 0, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
                return PNG;
            }
            if (startsWith(b, 0, "RIFF".getBytes()) && startsWith(b, 8, "WEBP".getBytes())) {
                return WEBP;
            }
            if (startsWith(b, 4, "ftyp".getBytes()) && b.length >= 12) {
                String brand = new String(Arrays.copyOfRange(b, 8, 12));
                if (brand.equals("avif") || brand.equals("avis")) {
                    return AVIF;
                }
                if (brand.startsWith("mp4") || brand.equals("isom") || brand.equals("iso2") || brand.equals("M4V ")) {
                    return MP4;
                }
            }
            return null;
        }

        private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
            if (data.length < offset + prefix.length) {
                return false;
            }
            for (int i = 0; i < prefix.length; i++) {
                if (data[offset + i] != prefix[i]) {
                    return false;
                }
            }
            return true;
        }
    }
}
