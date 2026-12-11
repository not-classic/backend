package com.notclassic.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.security.domain.Role;
import com.notclassic.support.AbstractIntegrationTest;
import com.notclassic.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Back-office Studio sur une base vierge : type de vêtement → zones → mockups → designs → visible dans le Studio. */
@AutoConfigureMockMvc
@Import(TestUsers.class)
class AdminStudioIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TestUsers testUsers;

    String admin;
    String suffix;
    long colorId;

    @BeforeEach
    void setUp() {
        admin = testUsers.bearer(Role.ADMIN);
        suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', 'X');
        colorId = jdbc.queryForObject("insert into color (code, name, hex_code) values (?, '{\"fr\":\"Noir\"}', '#111111') returning id",
                Long.class, "C" + suffix);
    }

    @Test
    void buildsAStudioGarmentFromScratch() throws Exception {
        long typeId = body(call(post("/api/v1/admin/garment-types"), """
                {"code":"TEE%s","name":{"fr":"Tee test","en":"Test tee"},"customBasePrice":11000,"customizable":true,
                 "colorIds":[%d]}""".formatted(suffix, colorId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customBasePrice.amount").value(11000))
                .andExpect(jsonPath("$.colorIds", contains((int) colorId)))).get("id").asLong();

        // Zone hors du mockup : refusée
        call(post("/api/v1/admin/print-zones"), zone(typeId, "CHEST_CENTER", 0.8, 0.3))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("studio.zone-out-of-mockup"));
        long zoneId = body(call(post("/api/v1/admin/print-zones"), zone(typeId, "CHEST_CENTER", 0.37, 0.26))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.extraPrice.amount").value(2500))).get("id").asLong();
        call(post("/api/v1/admin/print-zones"), zone(typeId, "CHEST_CENTER", 0.2, 0.2))
                .andExpect(status().isConflict());

        String mockup = """
                {"garmentTypeId":%d,"mannequin":"MALE","view":"FRONT","baseLayerUrl":"/m/base.png",
                 "maskUrl":"/m/mask.png","shadowLayerUrl":"/m/shadow.png","widthPx":1000,"heightPx":1200}""".formatted(typeId);
        call(post("/api/v1/admin/mockups"), mockup).andExpect(status().isCreated());
        call(post("/api/v1/admin/mockups"), mockup).andExpect(status().isConflict());

        // Design actif sans zone compatible : refusé
        call(post("/api/v1/admin/designs"), design("ACTIVE", "[]")).andExpect(status().isUnprocessableEntity());
        long designId = body(call(post("/api/v1/admin/designs"), design("ACTIVE", "[" + zoneId + "]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tags", contains("logo", "noir")))
                .andExpect(jsonPath("$.thumbnailUrl").value("/d/logo.png"))).get("id").asLong();

        // Visible dans le Studio public
        mvc.perform(get("/api/v1/studio/garment-types/" + typeId + "/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zones", hasSize(1)))
                .andExpect(jsonPath("$.mockups", hasSize(1)))
                .andExpect(jsonPath("$.colors[0].id").value(colorId));
        mvc.perform(get("/api/v1/designs").param("garmentTypeId", String.valueOf(typeId)))
                .andExpect(jsonPath("$", hasSize(1)));

        // Archivage puis suppression (jamais utilisé dans une création)
        call(put("/api/v1/admin/designs/" + designId), design("ARCHIVED", "[" + zoneId + "]")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/designs").param("garmentTypeId", String.valueOf(typeId))).andExpect(jsonPath("$", hasSize(0)));
        call(delete("/api/v1/admin/designs/" + designId), null).andExpect(status().isNoContent());

        call(get("/api/v1/admin/print-zones?garmentTypeId=" + typeId), null).andExpect(jsonPath("$", hasSize(1)));
        call(get("/api/v1/admin/mockups?garmentTypeId=" + typeId), null).andExpect(jsonPath("$[0].mannequin").value("MALE"));
    }

    @Test
    void studioAdminIsReservedToAdmins() throws Exception {
        mvc.perform(get("/api/v1/admin/designs").header("Authorization", testUsers.bearer(Role.OPERATOR)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/designs")).andExpect(status().isUnauthorized());
    }

    private static String zone(long typeId, String code, double x, double w) {
        return """
                {"garmentTypeId":%d,"code":"%s","name":{"fr":"Poitrine"},"view":"FRONT","x":%s,"y":0.3,
                 "width":%s,"height":0.24,"extraPrice":2500}""".formatted(typeId, code, x, w);
    }

    private static String design(String status, String zoneIds) {
        return """
                {"name":{"fr":"Logo test","en":"Test logo"},"fileUrl":"/d/logo.png","tags":["logo","noir","logo"],"premium":false,
                 "status":"%s","widthPx":1101,"heightPx":659,"zoneIds":%s}""".formatted(status, zoneIds);
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String content) throws Exception {
        request.header("Authorization", admin);
        if (content != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
