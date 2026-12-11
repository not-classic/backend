package com.notclassic.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.security.application.JwtService;
import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.Role;
import com.notclassic.security.infrastructure.AppUserRepository;
import com.notclassic.support.AbstractDemoIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Custom Studio de bout en bout sur les données de démo réelles (V4.1) : config, bibliothèque, devis, créations. */
class StudioDemoIT extends AbstractDemoIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    AppUserRepository users;
    @Autowired
    JwtService jwt;

    long tshirt;
    long polo;
    long black;
    long olive;
    long sizeM;
    long logoBlack;
    long notForEveryone;
    long mindset;
    long symbol;

    @BeforeEach
    void ids() {
        tshirt = id("select id from garment_type where code = 'TSHIRT'");
        polo = id("select id from garment_type where code = 'POLO'");
        black = id("select id from color where code = 'BLACK'");
        olive = id("select id from color where code = 'OLIVE'");
        sizeM = id("select id from size where label = 'M'");
        logoBlack = id("select id from design where file_url like '%logo-black.png'");
        notForEveryone = id("select id from design where file_url like '%not-for-everyone.png'");
        mindset = id("select id from design where file_url like '%mindset.png'");
        symbol = id("select id from design where file_url like '%symbol-red.png'");
    }

    @Test
    void listsCustomizableTypesWithTheirConfiguration() throws Exception {
        mvc.perform(get("/api/v1/studio/garment-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", containsInAnyOrder("TSHIRT", "POLO", "HOODIE")))
                .andExpect(jsonPath("$[0].preview.view").value("FRONT"))
                .andExpect(jsonPath("$[0].preview.mannequin").value("MALE"));

        mvc.perform(get("/api/v1/studio/garment-types/" + tshirt + "/config").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.basePrice.amount").value(12000))
                .andExpect(jsonPath("$.zones", hasSize(5)))
                .andExpect(jsonPath("$.zones[0].code").value("CHEST_CENTER"))
                .andExpect(jsonPath("$.zones[0].name").value("Chest"))
                .andExpect(jsonPath("$.mockups", hasSize(4)))
                .andExpect(jsonPath("$.mockups[0].maskUrl").value(matchesPattern("/demo/studio/mannequins/tshirt-[mf]-(front|back)-mask\\.webp")))
                .andExpect(jsonPath("$.colors[*].code", containsInAnyOrder("BLACK", "WHITE", "RED", "GREY")))
                .andExpect(jsonPath("$.sizes[*].label", containsInAnyOrder("XS", "S", "M", "L", "XL", "XXL")))
                .andExpect(jsonPath("$.sizeGuide.measurements.unit").value("cm"));

        // La veste n'est pas personnalisable
        long jacket = id("select id from garment_type where code = 'JACKET'");
        mvc.perform(get("/api/v1/studio/garment-types/" + jacket + "/config")).andExpect(status().isNotFound());
    }

    @Test
    void designLibraryFiltersByZoneGarmentAndTag() throws Exception {
        mvc.perform(get("/api/v1/designs")).andExpect(jsonPath("$", hasSize(7)));
        mvc.perform(get("/api/v1/designs").param("zone", "SLEEVE_LEFT"))
                .andExpect(jsonPath("$[*].name", containsInAnyOrder("Symbole", "Mindset")));
        mvc.perform(get("/api/v1/designs").param("zone", "SLEEVE_LEFT").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(jsonPath("$[*].name", containsInAnyOrder("Symbol", "Mindset")));
        mvc.perform(get("/api/v1/designs").param("tag", "logo")).andExpect(jsonPath("$", hasSize(2)));
        // Le polo n'a pas de zone « poitrine » (patte de boutonnage)
        mvc.perform(get("/api/v1/designs").param("zone", "CHEST_CENTER").param("garmentTypeId", String.valueOf(polo)))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/designs").param("tag", "exclusif"))
                .andExpect(jsonPath("$[0].premium").value(true))
                .andExpect(jsonPath("$[0].extraPrice.amount").value(3000))
                .andExpect(jsonPath("$[0].zoneIds").isArray());
    }

    @Test
    void quoteIsComputedServerSide() throws Exception {
        // 12 000 (base T-shirt) + poitrine 3 000 + dos 5 000 + design premium 3 000 = 23 000
        String body = quote(tshirt, black, placement(logoBlack, "CHEST_CENTER", 0.6, 0, 0, 0)
                + "," + placement(notForEveryone, "BACK", 1, 0, 0, 0));
        mvc.perform(post("/api/v1/studio/quote").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base.amount").value(12000))
                .andExpect(jsonPath("$.lines[0].zoneExtra.amount").value(3000))
                .andExpect(jsonPath("$.lines[1].designExtra.amount").value(3000))
                .andExpect(jsonPath("$.total.amount").value(23000))
                .andExpect(jsonPath("$.total.currency").value("XOF"));
    }

    @Test
    void invalidConfigurationsAreRejected() throws Exception {
        expectQueryError(quote(tshirt, black, placement(mindset, "CHEST_CENTER", 0.5, 0, 0, 0)), "studio.design-zone-incompatible");
        expectQueryError(quote(tshirt, black, placement(logoBlack, "CHEST_CENTER", 1, 0.3, 0, 0)), "studio.placement-out-of-zone");
        expectQueryError(quote(tshirt, black, placement(symbol, "CHEST_CENTER", 1, 0, 0, 45)), "studio.placement-out-of-zone");
        expectQueryError(quote(polo, black, placement(logoBlack, "CHEST_CENTER", 0.5, 0, 0, 0)), "studio.zone-not-available");
        expectQueryError(quote(tshirt, olive, placement(logoBlack, "BACK", 0.5, 0, 0, 0)), "studio.color-not-available");
        expectQueryError(quote(tshirt, black, placement(logoBlack, "BACK", 0.5, 0, 0, 0) + "," + placement(symbol, "BACK", 0.3, 0, 0, 0)),
                "studio.zone-already-used");
        // Validation de forme : échelle > 1 et aucune zone
        mvc.perform(post("/api/v1/studio/quote").contentType(MediaType.APPLICATION_JSON)
                        .content(quote(tshirt, black, placement(logoBlack, "BACK", 1.5, 0, 0, 0))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/studio/quote").contentType(MediaType.APPLICATION_JSON).content(quote(tshirt, black, "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void savedCreationIsSharedWithStoredPreviewsAndServerPrice() throws Exception {
        String request = creation(tshirt, black, sizeM, placement(logoBlack, "CHEST_CENTER", 0.8, 0, -0.05, 0), true)
                // Un prix envoyé par le client est ignoré (champ inconnu du contrat)
                .replace("\"save\":true", "\"save\":true,\"price\":{\"amount\":1,\"currency\":\"XOF\"}");
        JsonNode created = body(mvc.perform(post("/api/v1/customizations").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shareToken").value(matchesPattern("nc-[A-Za-z0-9]{10}")))
                .andExpect(jsonPath("$.price.amount").value(15000))
                .andExpect(jsonPath("$.sizeLabel").value("M"))
                .andExpect(jsonPath("$.locked").value(false)));

        String front = created.get("previewFrontUrl").asText();
        assertThat(front).startsWith("/api/v1/media/");
        mvc.perform(get(front)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));

        mvc.perform(get("/api/v1/customizations/" + created.get("shareToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.get("id").asText()))
                .andExpect(jsonPath("$.placements[0].zoneCode").value("CHEST_CENTER"))
                .andExpect(jsonPath("$.placements[0].offsetY").value(-0.05))
                .andExpect(jsonPath("$.garmentTypeCode").value("TSHIRT"));

        assertThat(jdbc.queryForObject("select count(*) from design_placement where customization_id = ?::uuid",
                Integer.class, created.get("id").asText())).isEqualTo(1);
        mvc.perform(get("/api/v1/customizations/nc-doesnotexist")).andExpect(status().isNotFound());
    }

    @Test
    void unsavedCreationHasNoShareTokenAndSavedOnesAreListedForTheirOwner() throws Exception {
        mvc.perform(post("/api/v1/customizations").contentType(MediaType.APPLICATION_JSON)
                        .content(creation(tshirt, black, sizeM, placement(symbol, "SLEEVE_LEFT", 1, 0, 0, 0), false)))
                .andExpect(status().isCreated())
                // Champs null omis par l'API (non_null) : pas de jeton de partage
                .andExpect(jsonPath("$.shareToken").doesNotExist())
                .andExpect(jsonPath("$.saved").value(false));

        mvc.perform(get("/api/v1/me/customizations")).andExpect(status().isUnauthorized());
        String bearer = customerBearer();
        mvc.perform(post("/api/v1/customizations").header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(creation(polo, olive, sizeM, placement(mindset, "CHEST_LEFT", 1, 0, 0, 0), true)))
                .andExpect(status().isCreated())
                // Polo 15 000 + cœur 2 000
                .andExpect(jsonPath("$.price.amount").value(17000));
        mvc.perform(get("/api/v1/me/customizations").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].garmentTypeCode").value("POLO"));
    }

    @Test
    void rejectsNonPngPreviewsAndUnknownSizes() throws Exception {
        String svg = creation(tshirt, black, sizeM, placement(symbol, "BACK", 0.5, 0, 0, 0), false)
                .replaceFirst("data:image/png;base64,[^\"]+", "data:image/svg+xml;base64,PHN2Zz4=");
        mvc.perform(post("/api/v1/customizations").contentType(MediaType.APPLICATION_JSON).content(svg))
                .andExpect(status().isBadRequest());
        long sizeXs = id("select id from size where label = 'XS'");
        // Le polo n'existe pas en XS (guide des tailles S → XXL)
        mvc.perform(post("/api/v1/customizations").contentType(MediaType.APPLICATION_JSON)
                        .content(creation(polo, black, sizeXs, placement(symbol, "BACK", 0.5, 0, 0, 0), false)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("studio.size-not-available"));
    }

    // ---------- Outils ----------

    private void expectQueryError(String body, String code) throws Exception {
        mvc.perform(post("/api/v1/studio/quote").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(code));
    }

    private static String placement(long designId, String zone, double scale, double ox, double oy, double rotation) {
        return "{\"designId\":%d,\"zoneCode\":\"%s\",\"scale\":%s,\"offsetX\":%s,\"offsetY\":%s,\"rotation\":%s}"
                .formatted(designId, zone, scale, ox, oy, rotation);
    }

    private static String quote(long garmentType, long color, String placements) {
        return "{\"garmentTypeId\":%d,\"colorId\":%d,\"mannequin\":\"MALE\",\"placements\":[%s]}"
                .formatted(garmentType, color, placements);
    }

    private static String creation(long garmentType, long color, long size, String placements, boolean save) throws Exception {
        String png = "data:image/png;base64," + Base64.getEncoder().encodeToString(png());
        return ("{\"garmentTypeId\":%d,\"colorId\":%d,\"sizeId\":%d,\"mannequin\":\"FEMALE\",\"placements\":[%s],"
                + "\"previewFront\":\"%s\",\"previewBack\":\"%s\",\"save\":%s}")
                .formatted(garmentType, color, size, placements, png, png, save);
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 24, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }

    private String customerBearer() {
        AppUser user = users.save(AppUser.newCustomer("studio-" + UUID.randomUUID() + "@test.local", "x"));
        return "Bearer " + jwt.issueAccessToken(user.getId(), user.getEmail(), Role.CUSTOMER);
    }

    private long id(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        assertThat(value).isNotNull();
        return value;
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
