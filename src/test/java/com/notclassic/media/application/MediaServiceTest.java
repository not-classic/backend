package com.notclassic.media.application;

import com.notclassic.media.application.MediaService.Folder;
import com.notclassic.media.application.MediaService.Upload;
import com.notclassic.shared.api.ApiException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaServiceTest {

    private final InMemoryStorage storage = new InMemoryStorage();
    private final MediaService service = new MediaService(storage);

    @Test
    void storesPngUnderUniqueKeyWithDimensionsAndFolder() throws IOException {
        Upload upload = service.upload(png(40, 30), Folder.PRODUCTS);

        assertThat(upload.key()).matches(MediaService.KEY_REGEX).endsWith(".png");
        assertThat(upload.contentType()).isEqualTo("image/png");
        assertThat(upload.width()).isEqualTo(40);
        assertThat(upload.height()).isEqualTo(30);
        assertThat(upload.url()).isEqualTo(MediaStorage.PUBLIC_PATH + upload.key());
        MediaStorage.NewMedia stored = storage.objects.get(upload.key());
        assertThat(stored.folder()).isEqualTo("PRODUCTS");
        assertThat(stored.width()).isEqualTo(40);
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
    void acceptsGlbModelsUpTo25Megabytes() {
        byte[] glb = new byte[12 * 1024 * 1024];
        System.arraycopy("glTF".getBytes(), 0, glb, 0, 4);
        Upload upload = service.upload(glb, Folder.MODELS);
        assertThat(upload.contentType()).isEqualTo("model/gltf-binary");
        assertThat(upload.key()).endsWith(".glb").matches(MediaService.KEY_REGEX);
        byte[] tooBig = new byte[(int) MediaService.MAX_MODEL_BYTES + 1];
        System.arraycopy("glTF".getBytes(), 0, tooBig, 0, 4);
        assertThatThrownBy(() -> service.upload(tooBig, Folder.MODELS)).isInstanceOf(ApiException.class);
    }

    @Test
    void reportsStorageFailureAs503() throws IOException {
        MediaStorage down = new InMemoryStorage() {
            @Override
            public String put(NewMedia media) {
                throw new StorageUnavailableException("down", new RuntimeException());
            }
        };
        assertThatThrownBy(() -> new MediaService(down).upload(png(2, 2), Folder.PRODUCTS))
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
        final Map<String, NewMedia> objects = new HashMap<>();

        @Override
        public String put(NewMedia media) {
            objects.put(media.key(), media);
            return PUBLIC_PATH + media.key();
        }

        @Override
        public Optional<StoredMedia> get(String key) {
            return Optional.ofNullable(objects.get(key)).map(m -> new StoredMedia(m.contentType(), m.content(), "x"));
        }

        @Override
        public Optional<String> sha256(String key) {
            return Optional.ofNullable(objects.get(key)).map(m -> "x");
        }

        @Override
        public void delete(String key) {
            objects.remove(key);
        }
    }
}
