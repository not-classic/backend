package com.notclassic.events;

import com.notclassic.security.domain.Role;
import com.notclassic.support.AbstractDemoIntegrationTest;
import com.notclassic.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** OUR EVENTS : pages publiques (données de démo) et gestion back-office. */
@Import(TestUsers.class)
class EventsIT extends AbstractDemoIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestUsers testUsers;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void publicListAndDetailExposeTiersAndIncludedItems() throws Exception {
        mvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("not-classic-night-ouaga"))
                .andExpect(jsonPath("$[0].fromPrice.amount").value(10000))
                .andExpect(jsonPath("$[0].onSale").value(true))
                .andExpect(jsonPath("$[2].past").value(true))
                .andExpect(jsonPath("$[2].soldOut").value(true));

        mvc.perform(get("/api/v1/events/not-classic-night-ouaga").header("Accept-Language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tiers", hasSize(3)))
                .andExpect(jsonPath("$.tiers[0].includedProduct").doesNotExist())
                .andExpect(jsonPath("$.tiers[0].remaining").doesNotExist())
                .andExpect(jsonPath("$.tiers[1].name").value("Entry + Essential Tee"))
                .andExpect(jsonPath("$.tiers[1].includedProduct.slug").value("essential-tee-noir"))
                .andExpect(jsonPath("$.tiers[1].includedProduct.options").isNotEmpty())
                .andExpect(jsonPath("$.tiers[2].remaining").value(3));

        // Vente pas encore ouverte → pas en vente
        mvc.perform(get("/api/v1/events/pop-up-bobo-dioulasso"))
                .andExpect(jsonPath("$.tiers[0].onSale").value(false));
        mvc.perform(get("/api/v1/events/inconnu")).andExpect(status().isNotFound());
    }

    @Test
    void adminManagesEventsAndTiers() throws Exception {
        String admin = testUsers.bearer(Role.ADMIN);
        Instant start = Instant.now().minus(400, ChronoUnit.DAYS); // passé : n'altère pas les stats « à venir »
        String body = """
                {"title":{"fr":"Soirée test","en":"Test night"},"venueName":"Le Loft","city":"Ouagadougou",
                 "startsAt":"%s","status":"DRAFT","featured":false}""".formatted(start);
        String created = mvc.perform(post("/api/v1/admin/events").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("soiree-test"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(created.replaceAll("^\\{\"id\":(\\d+).*$", "$1"));

        // Brouillon : invisible publiquement
        mvc.perform(get("/api/v1/events/soiree-test")).andExpect(status().isNotFound());

        String tier = """
                {"name":{"fr":"Accès + Tee"},"price":15000,"quantity":50,"includedProductId":%d}"""
                .formatted(jdbc.queryForObject("select id from product where slug = 'essential-tee-noir'", Long.class));
        String withTier = mvc.perform(post("/api/v1/admin/events/" + id + "/tiers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(tier))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacity").value(50))
                .andExpect(jsonPath("$.tiers[0].remaining").value(50))
                .andReturn().getResponse().getContentAsString();
        long tierId = Long.parseLong(withTier.replaceAll("^.*\"tiers\":\\[\\{\"id\":(\\d+).*$", "$1"));

        mvc.perform(post("/api/v1/admin/events/" + id + "/tiers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":{\"fr\":\"X\"},\"price\":1,\"quantity\":5,\"includedProductId\":999999}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/admin/events/" + id).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body.replace("\"DRAFT\"", "\"PUBLISHED\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        mvc.perform(get("/api/v1/events/soiree-test")).andExpect(status().isOk()).andExpect(jsonPath("$.past").value(true));

        // Billets vendus → suppression refusée (annuler à la place)
        jdbc.update("update event_ticket_tier set sold_quantity = 2 where id = ?", tierId);
        mvc.perform(delete("/api/v1/admin/events/" + id).header("Authorization", admin)).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/admin/events/" + id + "/tiers/" + tierId).header("Authorization", admin)).andExpect(status().isConflict());
        jdbc.update("update event_ticket_tier set sold_quantity = 0 where id = ?", tierId);
        mvc.perform(delete("/api/v1/admin/events/" + id + "/tiers/" + tierId).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tiers", hasSize(0)));
        mvc.perform(delete("/api/v1/admin/events/" + id).header("Authorization", admin)).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/admin/events").header("Authorization", testUsers.bearer(Role.OPERATOR))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/events").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":{\"fr\":\"\"}}"))
                .andExpect(status().isBadRequest());
    }
}
