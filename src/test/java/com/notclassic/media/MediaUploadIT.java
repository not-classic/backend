package com.notclassic.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.media.application.MediaStorage;
import com.notclassic.security.domain.Role;
import com.notclassic.support.AbstractIntegrationTest;
import com.notclassic.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Endpoint d'upload de bout en bout (sécurité, multipart, détection du type, réponse).
 * Le stockage est remplacé par une implémentation en mémoire : l'image MinIO n'est plus publiée sur les
 * registres publics (voir PROGRESS.md) ; l'adaptateur S3 sera testé contre le serveur S3 de dev retenu.
 */
@AutoConfigureMockMvc
@Import({TestUsers.class, MediaUploadIT.InMemoryStorageConfig.class})
class MediaUploadIT extends AbstractIntegrationTest {

    @TestConfiguration
    static class InMemoryStorageConfig {
        @Bean
        @Primary
        InMemoryStorage inMemoryStorage() {
            return new InMemoryStorage();
        }
    }

    static class InMemoryStorage implements MediaStorage {
        final Map<String, String> contentTypes = new ConcurrentHashMap<>();

        @Override
        public String put(String key, byte[] content, String contentType) {
            contentTypes.put(key, contentType);
            return "https://media.test/" + key;
        }

        @Override
        public void delete(String key) {
            contentTypes.remove(key);
        }

        @Override
        public void ensureBucket() {
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    TestUsers testUsers;
    @Autowired
    InMemoryStorage storage;

    @Test
    void uploadsImageToStorage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "polo.png", "image/png", png());
        String response = mvc.perform(multipart("/api/v1/admin/media").file(file).param("folder", "COLLECTIONS")
                        .header("Authorization", testUsers.bearer(Role.ADMIN)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.width").value(64))
                .andExpect(jsonPath("$.height").value(48))
                .andReturn().getResponse().getContentAsString();
        JsonNode body = json.readTree(response);
        String key = body.get("key").asText();
        assertThat(key).startsWith("collections/");
        assertThat(body.get("url").asText()).isEqualTo("https://media.test/" + key);
        assertThat(storage.contentTypes).containsEntry(key, "image/png");
    }

    @Test
    void rejectsDisguisedFilesAndNonAdmins() throws Exception {
        // Script déguisé en image : refusé sur la signature des octets, pas sur le nom ni le Content-Type
        MockMultipartFile fake = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "<script>alert(1)</script>".getBytes());
        mvc.perform(multipart("/api/v1/admin/media").file(fake).header("Authorization", testUsers.bearer(Role.ADMIN)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("media.unsupported-type"));

        mvc.perform(multipart("/api/v1/admin/media").file(new MockMultipartFile("file", "a.png", "image/png", png()))
                        .header("Authorization", testUsers.bearer(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/admin/media").file(new MockMultipartFile("file", "a.png", "image/png", png())))
                .andExpect(status().isUnauthorized());
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }
}
