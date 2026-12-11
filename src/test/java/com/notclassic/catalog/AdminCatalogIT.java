package com.notclassic.catalog;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Back-office catalogue de bout en bout : produit → variante → publication → média → visible en boutique. */
@AutoConfigureMockMvc
@Import(TestUsers.class)
class AdminCatalogIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TestUsers testUsers;

    String admin;
    long categoryId;
    long garmentTypeId;
    long colorId;
    long sizeM;
    long sizeL;
    String suffix;

    @BeforeEach
    void referenceData() {
        admin = testUsers.bearer(Role.ADMIN);
        suffix = UUID.randomUUID().toString().substring(0, 8);
        categoryId = jdbc.queryForObject("insert into category (slug, name) values (?, '{\"fr\":\"Polos\"}') returning id",
                Long.class, "polos-" + suffix);
        garmentTypeId = jdbc.queryForObject("insert into garment_type (code, name) values (?, '{\"fr\":\"Polo\"}') returning id",
                Long.class, "POLO" + suffix.toUpperCase());
        colorId = jdbc.queryForObject("insert into color (code, name, hex_code) values (?, '{\"fr\":\"Noir\",\"en\":\"Black\"}', '#111111') returning id",
                Long.class, "BLACK" + suffix.toUpperCase());
        sizeM = jdbc.queryForObject("insert into size (label, sort_order) values (?, 30) returning id", Long.class, "M" + suffix.substring(0, 4));
        sizeL = jdbc.queryForObject("insert into size (label, sort_order) values (?, 40) returning id", Long.class, "L" + suffix.substring(0, 4));
    }

    @Test
    void fullProductLifecycle() throws Exception {
        // Création : slug dérivé du nom français
        JsonNode created = body(call(post("/api/v1/admin/products"), productJson(null, 25000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.basePrice.amount").value(25000))
                .andExpect(jsonPath("$.basePrice.currency").value("XOF")));
        long id = created.get("id").asLong();
        String slug = created.get("slug").asText();
        assertThat(slug).startsWith("polo-test-");

        // Publication refusée sans variante (RG : produit invendable)
        call(patch("/api/v1/admin/products/" + id + "/status"), "{\"status\":\"ACTIVE\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("catalog.product-not-publishable"));

        // Variante + stock initial journalisé
        call(post("/api/v1/admin/products/" + id + "/variants"), variantJson(sizeM, 5))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variants[0].stockQuantity").value(5))
                .andExpect(jsonPath("$.variants[0].sku").isNotEmpty());
        call(post("/api/v1/admin/products/" + id + "/variants"), variantJson(sizeM, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog.variant-duplicate"));
        JsonNode withL = body(call(post("/api/v1/admin/products/" + id + "/variants"), variantJson(sizeL, 0))
                .andExpect(status().isCreated()));
        long variantL = withL.get("variants").get(1).get("id").asLong();

        // Ajustement de stock → mouvement ADJUSTMENT
        call(put("/api/v1/admin/products/" + id + "/variants/" + variantL), variantJson(sizeL, 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants[1].stockLevel").value("LOW_STOCK"));
        assertThat(jdbc.queryForList("select reason from stock_movement where product_variant_id = ?",
                String.class, variantL)).containsExactly("ADJUSTMENT");

        call(post("/api/v1/admin/products/" + id + "/media"),
                "{\"url\":\"/demo/x.webp\",\"view\":\"FRONT\",\"altText\":{\"fr\":\"Face\",\"en\":\"Front\"}}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media[0].url").value("/demo/x.webp"));

        // Invisible en boutique tant qu'il est en brouillon
        mvc.perform(get("/api/v1/catalog/products/" + slug)).andExpect(status().isNotFound());

        call(patch("/api/v1/admin/products/" + id + "/status"), "{\"status\":\"ACTIVE\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());

        mvc.perform(get("/api/v1/catalog/products/" + slug).header("Accept-Language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Polo test EN"))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.variants.length()").value(2))
                .andExpect(jsonPath("$.colors[0].name").value("Black"))
                .andExpect(jsonPath("$.media[0].alt").value("Front"));

        mvc.perform(get("/api/v1/catalog/products").param("category", "polos-" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].image.url").value("/demo/x.webp"))
                .andExpect(jsonPath("$.page.totalElements").value(1));

        // Suppression
        call(delete("/api/v1/admin/products/" + id), null).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/catalog/products/" + slug)).andExpect(status().isNotFound());
    }

    @Test
    void collectionsKeepProductOrder() throws Exception {
        long p1 = body(call(post("/api/v1/admin/products"), productJson("first-" + suffix, 100))).get("id").asLong();
        long p2 = body(call(post("/api/v1/admin/products"), productJson("second-" + suffix, 200))).get("id").asLong();
        String collection = """
                {"name":{"fr":"Drop test %s"},"type":"LIMITED_EDITION","featured":true,"productIds":[%d,%d]}
                """.formatted(suffix, p2, p1);
        JsonNode created = body(call(post("/api/v1/admin/collections"), collection)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("LIMITED_EDITION")));
        assertThat(created.get("productIds").get(0).asLong()).isEqualTo(p2);

        long cid = created.get("id").asLong();
        call(put("/api/v1/admin/collections/" + cid), collection.replace("[%d,%d]".formatted(p2, p1), "[%d]".formatted(p1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productIds.length()").value(1))
                .andExpect(jsonPath("$.productIds[0]").value(p1));

        // Le produit voit sa collection côté admin
        call(get("/api/v1/admin/products/" + p1), null)
                .andExpect(jsonPath("$.collectionIds[0]").value(cid));
    }

    @Test
    void validationAndConflicts() throws Exception {
        call(post("/api/v1/admin/products"), """
                {"name":{"en":"No french"},"basePrice":100,"categoryId":%d,"garmentTypeId":%d}
                """.formatted(categoryId, garmentTypeId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        call(post("/api/v1/admin/products"), productJson("dup-" + suffix, 100)).andExpect(status().isCreated());
        call(post("/api/v1/admin/products"), productJson("dup-" + suffix, 100))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog.slug-taken"));

        call(post("/api/v1/admin/categories"), "{\"slug\":\"Bad Slug\",\"name\":{\"fr\":\"X\"}}")
                .andExpect(status().isBadRequest());

        // Catégorie utilisée par des produits : suppression refusée
        call(delete("/api/v1/admin/categories/" + categoryId), null).andExpect(status().isConflict());

        call(get("/api/v1/admin/catalog/reference-data"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sizes").isArray())
                .andExpect(jsonPath("$.garmentTypes").isArray());
    }

    @Test
    void adminRoutesAreRestricted() throws Exception {
        mvc.perform(get("/api/v1/admin/products")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/products").header("Authorization", testUsers.bearer(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        // L'opérateur logistique n'administre pas le catalogue
        mvc.perform(get("/api/v1/admin/products").header("Authorization", testUsers.bearer(Role.OPERATOR)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void settingsAreValidatedAndPrivateOnesHidden() throws Exception {
        call(put("/api/v1/admin/settings/whatsapp.invite.url"), "{\"value\":\"https://evil.example.com\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("settings.invalid-value"));
        call(put("/api/v1/admin/settings/whatsapp.invite.url"), "{\"value\":\"https://chat.whatsapp.com/NotClassic2026\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("https://chat.whatsapp.com/NotClassic2026"));
        call(put("/api/v1/admin/settings/unknown.key"), "{\"value\":\"x\"}").andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/content/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['checkout.cod.enabled']").value("true"))
                .andExpect(jsonPath("$['home.hero.media_url']").exists())
                .andExpect(jsonPath("$['whatsapp.invite.url']").doesNotExist());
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

    private String productJson(String slug, long price) {
        return """
                {%s"name":{"fr":"Polo test %s","en":"Polo test EN"},"description":{"fr":"Desc"},
                 "composition":{"fr":"100 %% coton","en":"100%% cotton"},"basePrice":%d,"exclusive":false,
                 "categoryId":%d,"garmentTypeId":%d}
                """.formatted(slug == null ? "" : "\"slug\":\"" + slug + "\",", suffix, price, categoryId, garmentTypeId);
    }

    private String variantJson(long sizeId, int stock) {
        return "{\"colorId\":%d,\"sizeId\":%d,\"stockQuantity\":%d}".formatted(colorId, sizeId, stock);
    }
}
