package com.notclassic.analytics;

import com.notclassic.security.application.JwtService;
import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.Role;
import com.notclassic.security.infrastructure.AppUserRepository;
import com.notclassic.support.AbstractDemoIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tableau de bord sur les données de démo + deux commandes insérées : une payée (compte), une en attente (non). */
class DashboardIT extends AbstractDemoIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    AppUserRepository users;
    @Autowired
    JwtService jwt;

    @Test
    void aggregatesSalesCatalogStockAndStudioActivity() throws Exception {
        long zone = jdbc.queryForObject("insert into shipping_zone (code, name, country_codes) values (?, '{\"fr\":\"BF\"}', '{BF}') returning id",
                Long.class, "DASH-" + UUID.randomUUID().toString().substring(0, 8));
        long method = jdbc.queryForObject("insert into shipping_method (zone_id, code, name, fee_minor) values (?, 'C', '{\"fr\":\"C\"}', 1000) returning id",
                Long.class, zone);
        long paid = order(method, "PAYEE", 26000);
        order(method, "EN_ATTENTE_PAIEMENT", 16000);
        jdbc.update("""
                insert into order_item (order_id, product_variant_id, product_name_snapshot, size_label, color_name, quantity, unit_price_minor)
                select ?, v.id, 'Mindset Polo — Blanc', 'M', 'Blanc', 1, 25000 from product_variant v where v.sku like '%WHITE-M' limit 1
                """, paid);

        mvc.perform(get("/api/v1/admin/stats/dashboard").param("days", "7").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(7))
                .andExpect(jsonPath("$.currency").value("XOF"))
                .andExpect(jsonPath("$.current.revenue").value(26000))
                .andExpect(jsonPath("$.current.orders").value(1))
                .andExpect(jsonPath("$.current.averageBasket").value(26000))
                .andExpect(jsonPath("$.current.pendingOrders").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.previous.revenue").value(0))
                .andExpect(jsonPath("$.revenueByDay", hasSize(7)))
                .andExpect(jsonPath("$.revenueByDay[6].value").value(26000))
                .andExpect(jsonPath("$.creationsByDay", hasSize(7)))
                .andExpect(jsonPath("$.ordersByStatus[*].label", hasItem("PAYEE")))
                .andExpect(jsonPath("$.topProducts[0].label").value("Mindset Polo — Blanc"))
                .andExpect(jsonPath("$.catalog.activeProducts").value(7))
                .andExpect(jsonPath("$.catalog.draftProducts").value(1))
                .andExpect(jsonPath("$.catalog.designs").value(7))
                .andExpect(jsonPath("$.stockAlerts[0].available").value(0))
                .andExpect(jsonPath("$.stockAlerts[*].sku", hasItem(org.hamcrest.Matchers.containsString("BLACK_CAMO-L"))));

        mvc.perform(get("/api/v1/admin/stats/sales").param("from", "2026-01-01").param("to", "2026-01-31").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(31)));
        mvc.perform(get("/api/v1/admin/stats/dashboard").param("days", "0").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dashboardIsAdminOnly() throws Exception {
        mvc.perform(get("/api/v1/admin/stats/dashboard")).andExpect(status().isUnauthorized());
        AppUser op = AppUser.newCustomer("op-" + UUID.randomUUID() + "@test.local", "x");
        ReflectionTestUtils.setField(op, "role", Role.OPERATOR);
        users.save(op);
        mvc.perform(get("/api/v1/admin/stats/dashboard").header("Authorization", "Bearer " + jwt.issueAccessToken(op.getId(), op.getEmail(), Role.OPERATOR)))
                .andExpect(status().isForbidden());
    }

    private long order(long methodId, String status, long total) {
        return jdbc.queryForObject("""
                insert into customer_order (number, status, access_token_hash, email, phone, shipping_address, shipping_country,
                    shipping_method_id, subtotal_minor, shipping_fee_minor, total_minor, paid_at)
                values (?, ?, repeat('a', 64), 'c@test.bf', '+22670000000', '{"city":"Ouagadougou"}', 'BF', ?, ?, 1000, ?,
                        case when ? = 'PAYEE' then now() end)
                returning id""", Long.class,
                "NC-20261209-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase().replaceAll("[^A-Z0-9]", "X"),
                status, methodId, total - 1000, total, status);
    }

    private String admin() {
        AppUser a = AppUser.newCustomer("dash-" + UUID.randomUUID() + "@test.local", "x");
        ReflectionTestUtils.setField(a, "role", Role.ADMIN);
        users.save(a);
        return "Bearer " + jwt.issueAccessToken(a.getId(), a.getEmail(), Role.ADMIN);
    }
}
