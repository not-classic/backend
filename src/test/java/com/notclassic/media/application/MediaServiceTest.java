package com.notclassic.media.application;

import com.notclassic.media.application.MediaService.Folder;
import com.notclassic.media.application.MediaService.Upload;
import com.notclassic.shared.api.ApiException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaServiceTest {

    private final InMemoryStorage storage = new InMemoryStorage();
    private final MediaService service = new MediaService(storage,
            Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void storesPngUnderDatedUniqueKeyWithDimensions() throws IOException {
        Upload upload = service.upload(png(40, 30), Folder.PRODUCTS);

        assertThat(upload.key()).matches("products/2026/12/[0-9a-f-]{36}\\.png");
        assertThat(upload.contentType()).isEqualTo("image/png");
        assertThat(upload.width()).isEqualTo(40);
        assertThat(upload.height()).isEqualTo(30);
        assertThat(storage.objects).containsKey(upload.key());
        assertThat(upload.url()).isEqualTo("https://media.test/" + upload.key());
    }

    @Test
    void detectsTypeFromBytesNotFromName() {
        byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
        byte[] mp4 = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0};
        byte[] avif = {0, 0, 0, 0x1C, 'f', 't', 'y', 'p', 'a', 'v', 'i', 'f', 0, 0};
        assertThat(service.upload(webp, Folder.CONTENT).contentType()).isEqualTo("image/webp");
        assertThat(service.upload(mp4, Folder.CONTENT).contentType()).isEqualTo("video/mp4");
        assertThat(service.upload(avif, Folder.CONTENT).key()).endsWith(".avif");
    }

    @Test
    void rejectsUnsupportedEmptyAndCorruptedFiles() {
        assertThatThrownBy(() -> service.upload("<svg onload=alert(1)>".getBytes(), Folder.PRODUCTS))
                .isInstanceOf(ApiException.class).hasMessageContaining("Only JPEG");
        assertThatThrownBy(() -> service.upload(new byte[0], Folder.PRODUCTS)).isInstanceOf(ApiException.class);
        byte[] fakeJpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
        assertThatThrownBy(() -> service.upload(fakeJpeg, Folder.PRODUCTS))
                .isInstanceOf(ApiException.class).hasMessageContaining("could not be read");
        assertThat(storage.objects).isEmpty();
    }

    @Test
    void rejectsFilesOverTenMegabytes() {
        byte[] big = new byte[(int) MediaService.MAX_BYTES + 1];
        big[0] = (byte) 0xFF;
        big[1] = (byte) 0xD8;
        big[2] = (byte) 0xFF;
        assertThatThrownBy(() -> service.upload(big, Folder.PRODUCTS)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("media.too-large");
    }

    @Test
    void reportsUnavailableStorageAs503() throws IOException {
        MediaStorage down = new InMemoryStorage() {
            @Override
            public String put(String key, byte[] content, String contentType) {
                throw new MediaStorage.StorageUnavailableException("down", new RuntimeException());
            }
        };
        MediaService failing = new MediaService(down, Clock.systemUTC());
        assertThatThrownBy(() -> failing.upload(png(2, 2), Folder.PRODUCTS))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    assertThat(((ApiException) e).getStatus().value()).isEqualTo(503);
                    assertThat(((ApiException) e).getCode()).isEqualTo("media.storage-unavailable");
                });
    }

    static byte[] png(int w, int h) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    static class InMemoryStorage implements MediaStorage {
        final Map<String, byte[]> objects = new HashMap<>();

        @Override
        public String put(String key, byte[] content, String contentType) {
            objects.put(key, content);
            return "https://media.test/" + key;
        }

        @Override
        public void delete(String key) {
            objects.remove(key);
        }

        @Override
        public void ensureBucket() {
        }
    }
}
