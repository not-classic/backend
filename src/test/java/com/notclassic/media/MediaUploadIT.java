package com.notclassic.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.security.domain.Role;
import com.notclassic.shared.crypto.Hashing;
import com.notclassic.support.AbstractIntegrationTest;
import com.notclassic.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Upload → stockage PostgreSQL (media_file) → diffusion publique avec cache, ETag et Range. */
@AutoConfigureMockMvc
@Import(TestUsers.class)
class MediaUploadIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    TestUsers testUsers;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void uploadedImageIsStoredInPostgresAndServedBack() throws Exception {
        byte[] png = png(64, 48);
        String response = mvc.perform(multipart("/api/v1/admin/media")
                        .file(new MockMultipartFile("file", "polo.png", "image/png", png))
                        .param("folder", "COLLECTIONS")
                        .header("Authorization", testUsers.bearer(Role.ADMIN)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.width").value(64))
                .andExpect(jsonPath("$.height").value(48))
                .andReturn().getResponse().getContentAsString();
        JsonNode body = json.readTree(response);
        String key = body.get("key").asText();
        String url = body.get("url").asText();
        assertThat(url).isEqualTo("/api/v1/media/" + key);

        Map<String, Object> row = jdbc.queryForMap(
                "select folder, content_type, size_bytes, sha256, width, octet_length(data) as len from media_file where storage_key = ?", key);
        assertThat(row).containsEntry("folder", "COLLECTIONS").containsEntry("content_type", "image/png")
                .containsEntry("size_bytes", png.length).containsEntry("len", png.length).containsEntry("width", 64)
                .containsEntry("sha256", Hashing.sha256Hex(png));

        // Diffusion publique (sans authentification), immuable et identique octet pour octet
        String etag = mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(png))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("immutable")))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(etag).isEqualTo('"' + Hashing.sha256Hex(png) + '"');

        mvc.perform(get(url).header(HttpHeaders.IF_NONE_MATCH, etag)).andExpect(status().isNotModified());

        // Requête partielle (lecture vidéo, reprise de téléchargement)
        mvc.perform(get(url).header(HttpHeaders.RANGE, "bytes=0-9"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-9/" + png.length))
                .andExpect(content().bytes(Arrays.copyOfRange(png, 0, 10)));
    }

    @Test
    void unknownOrMalformedKeysAreNotFound() throws Exception {
        mvc.perform(get("/api/v1/media/00000000-0000-0000-0000-000000000000.png")).andExpect(status().isNotFound());
        // Traversée de chemin : rejetée dès le pare-feu HTTP de Spring Security (400), avant le contrôleur
        mvc.perform(get("/api/v1/media/..%2F..%2Fetc%2Fpasswd")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/media/not-a-key.exe")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsDisguisedFilesAndNonAdmins() throws Exception {
        // Script déguisé en image : refusé sur la signature des octets, pas sur le nom ni le Content-Type
        MockMultipartFile fake = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "<script>alert(1)</script>".getBytes());
        mvc.perform(multipart("/api/v1/admin/media").file(fake).header("Authorization", testUsers.bearer(Role.ADMIN)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("media.unsupported-type"));

        mvc.perform(multipart("/api/v1/admin/media").file(new MockMultipartFile("file", "a.png", "image/png", png(2, 2)))
                        .header("Authorization", testUsers.bearer(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/admin/media").file(new MockMultipartFile("file", "a.png", "image/png", png(2, 2))))
                .andExpect(status().isUnauthorized());
    }

    private static byte[] png(int w, int h) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }
}
