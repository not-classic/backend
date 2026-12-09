package com.notclassic.ordering;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.ordering.application.OrderService;
import com.notclassic.security.domain.Role;
import com.notclassic.support.AbstractDemoIntegrationTest;
import com.notclassic.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours d'achat d'articles sur les données de démo : devis, commande, paiement à la livraison (seul moyen
 * pour l'instant), validation de l'encaissement et de la livraison au back-office, expiration, client connecté.
 */
@Import(TestUsers.class)
class CheckoutIT extends AbstractDemoIntegrationTest {

    private static final String TOKEN = "X-Order-Token";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TestUsers testUsers;
    @Autowired
    OrderService orderService;

    private final ObjectMapper json = new ObjectMapper();

    private long variant(String sku) {
        return jdbc.queryForObject("select id from product_variant where sku = ?", Long.class, sku);
    }

    private int[] stock(long variantId) {
        return jdbc.queryForObject("select stock_quantity, reserved_quantity from product_variant where id = ?",
                (rs, i) -> new int[]{rs.getInt(1), rs.getInt(2)}, variantId);
    }

    private long teeTier() {
        return jdbc.queryForObject("""
                select t.id from event_ticket_tier t join event e on e.id = t.event_id
                where e.slug = 'not-classic-night-ouaga' and t.position = 1""", Long.class);
    }

    private long method(String zone) {
        return jdbc.queryForObject("select m.id from shipping_method m join shipping_zone z on z.id = m.zone_id where z.code = ?",
                Long.class, zone);
    }

    private String lines(long variantId, int qty) {
        return "[{\"variantId\":" + variantId + ",\"quantity\":" + qty + "}]";
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private JsonNode createOrder(String lines, String city, long methodId, String promo) throws Exception {
        String req = """
                {"lines":%s,"email":"Awa@Test.bf","phone":"+226 70 00 00 00","locale":"fr",
                 "address":{"fullName":"Awa Ouédraogo","line1":"Ouaga 2000, rue 12","city":"%s","country":"BF"},
                 "shippingMethodId":%d%s}""".formatted(lines, city, methodId, promo == null ? "" : ",\"promoCode\":\"" + promo + "\"");
        return body(mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(req))
                .andExpect(status().isCreated()));
    }

    private ResultActions pay(JsonNode order, String method) throws Exception {
        return mvc.perform(post("/api/v1/orders/" + order.get("number").asText() + "/payments")
                .header(TOKEN, order.get("accessToken").asText())
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"" + method + "\"}"));
    }

    private long id(JsonNode order) {
        return jdbc.queryForObject("select id from customer_order where number = ?", Long.class, order.get("number").asText());
    }

    @Test
    void quoteRecomputesPricesAndOffersOnlyCashOnDelivery() throws Exception {
        long poloM = variant("NC-POLO-1-WHITE-M");
        long teeL = variant("NC-TSHIRT-4-BLACK-L");

        // Les billets ont leur propre parcours
        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON).content("{\"lines\":[{\"ticketTierId\":"
                        + teeTier() + ",\"variantId\":" + teeL + ",\"quantity\":1}],\"country\":\"BF\",\"city\":\"Ouagadougou\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("order.tickets-separate"));

        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + lines(poloM, 2) + ",\"country\":\"BF\",\"city\":\"ouagadougou\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("XOF"))
                .andExpect(jsonPath("$.lines[0].unitPrice.amount").value(25000))
                .andExpect(jsonPath("$.subtotal.amount").value(50000))
                .andExpect(jsonPath("$.shippingOptions[0].code").value("COURSIER"))
                .andExpect(jsonPath("$.shippingOptions[0].free").value(true)) // offert dès 50 000 F
                .andExpect(jsonPath("$.total.amount").value(50000))
                .andExpect(jsonPath("$.paymentMethods", contains("CASH_ON_DELIVERY")))
                .andExpect(jsonPath("$.orderable").value(true));

        // Hors Ouagadougou aussi (paiement au retrait en gare)
        long soldOut = variant("NC-POLO-1-WHITE-XXL");
        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + lines(soldOut, 1) + ",\"country\":\"BF\",\"city\":\"Bobo-Dioulasso\"}"))
                .andExpect(jsonPath("$.lines[0].issue").value("SOLD_OUT"))
                .andExpect(jsonPath("$.shippingOptions[0].code").value("TRANSPORT"))
                .andExpect(jsonPath("$.paymentMethods", contains("CASH_ON_DELIVERY")))
                .andExpect(jsonPath("$.orderable").value(false));

        // International : euros au taux fixe, aucun moyen de paiement pour l'instant
        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + lines(poloM, 1) + ",\"country\":\"FR\",\"city\":\"Paris\",\"promoCode\":\"nope\"}"))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.lines[0].unitPrice.amount").value(3811))
                .andExpect(jsonPath("$.promo.rejection").value("UNKNOWN"))
                .andExpect(jsonPath("$.paymentMethods", empty()));

        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"lines":%s,"email":"a@b.bf","phone":"+22670000000","shippingMethodId":%d,
                         "address":{"fullName":"A","line1":"B","city":"Ouagadougou","country":"BF"}}"""
                        .formatted(lines(soldOut, 1), method("OUAGADOUGOU"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("stock.insufficient"));
    }

    @Test
    void cashOnDeliveryIsValidatedPaidThenDeliveredByTheAdmin() throws Exception {
        long poloL = variant("NC-POLO-1-WHITE-L");
        int[] before = stock(poloL);
        String admin = testUsers.bearer(Role.ADMIN);
        mvc.perform(post("/api/v1/admin/promo-codes").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"cod-test-10\",\"type\":\"PERCENTAGE\",\"value\":10,\"maxUses\":5}"))
                .andExpect(status().isCreated());

        JsonNode order = createOrder(lines(poloL, 1), "Ouagadougou", method("OUAGADOUGOU"), "cod-test-10");
        assertThat(order.at("/total/amount").asLong()).isEqualTo(25000 - 2500 + 1500);
        assertThat(order.get("paymentMethods").toString()).isEqualTo("[\"CASH_ON_DELIVERY\"]");

        // Paiements en ligne indisponibles pour l'instant
        pay(order, "ORANGE_MONEY").andExpect(status().isUnprocessableEntity());
        pay(order, "CARD").andExpect(status().isUnprocessableEntity());

        pay(order, "CASH_ON_DELIVERY").andExpect(status().isCreated()).andExpect(jsonPath("$.orderStatus").value("CONFIRMEE"));
        assertThat(stock(poloL)).containsExactly(before[0] - 1, before[1]);
        assertThat(jdbc.queryForObject("select used_count from promo_code where code = 'COD-TEST-10'", Integer.class)).isEqualTo(1);

        long id = id(order);
        // PAYEE ne se pose pas à la main : uniquement via « paiement reçu »
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAYEE\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/admin/orders/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.nextStates", hasItem("LIVREE")));

        // Encaissement constaté puis livraison
        mvc.perform(post("/api/v1/admin/orders/" + id + "/payment-received").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("CASH_ON_DELIVERY"))
                .andExpect(jsonPath("$.status").value("CONFIRME"));
        mvc.perform(post("/api/v1/admin/orders/" + id + "/payment-received").header("Authorization", admin))
                .andExpect(status().isConflict()); // rien n'attend plus de validation
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header(TOKEN, order.get("accessToken").asText()))
                .andExpect(jsonPath("$.orderStatus").value("PAYEE"))
                .andExpect(jsonPath("$.paymentStatus").value("CONFIRME"));
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"LIVREE\",\"note\":\"Remis par Issa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIVREE"))
                .andExpect(jsonPath("$.shipment.status").value("DELIVERED"))
                .andExpect(jsonPath("$.notes").value(containsString("Remis par Issa")));

        // Livrée d'abord, encaissement noté ensuite : l'état reste LIVREE
        JsonNode second = createOrder(lines(poloL, 1), "Bobo-Dioulasso", method("BURKINA"), null);
        pay(second, "CASH_ON_DELIVERY").andExpect(status().isCreated());
        mvc.perform(patch("/api/v1/admin/orders/" + id(second) + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"LIVREE\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/orders/" + id(second) + "/payment-received").header("Authorization", admin))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select status from customer_order where id = ?", String.class, id(second))).isEqualTo("LIVREE");
        assertThat(jdbc.queryForObject("select paid_at is not null from customer_order where id = ?", Boolean.class, id(second))).isTrue();

        // Clients : pas d'accès à la validation
        mvc.perform(post("/api/v1/admin/orders/" + id + "/payment-received").header("Authorization", testUsers.bearer(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void unpaidCheckoutReservationExpiresAndReleasesStock() throws Exception {
        long teeS = variant("NC-TSHIRT-4-BLACK-S");
        int[] before = stock(teeS);
        JsonNode order = createOrder(lines(teeS, 3), "Ouagadougou", method("OUAGADOUGOU"), null);
        assertThat(stock(teeS)[1]).isEqualTo(before[1] + 3);

        String number = order.get("number").asText();
        jdbc.update("update customer_order set reservation_expires_at = now() - interval '1 minute' where number = ?", number);
        long id = id(order);
        assertThat(orderService.expiredReservations()).contains(id);
        assertThat(orderService.expire(id)).isTrue();
        assertThat(orderService.expire(id)).isFalse(); // idempotent

        assertThat(stock(teeS)).containsExactly(before[0], before[1]);
        pay(order, "CASH_ON_DELIVERY").andExpect(status().isConflict());
    }

    @Test
    void signedInCustomerSeesTheirOrders() throws Exception {
        String customer = testUsers.bearer(Role.CUSTOMER);
        String req = """
                {"lines":%s,"email":"client@test.bf","phone":"+22670000000","shippingMethodId":%d,
                 "address":{"fullName":"Client","line1":"Rue 1","city":"Ouagadougou","country":"BF"}}"""
                .formatted(lines(variant("NC-TSHIRT-4-BLACK-M"), 1), method("OUAGADOUGOU"));
        JsonNode order = body(mvc.perform(post("/api/v1/orders").header("Authorization", customer)
                .contentType(MediaType.APPLICATION_JSON).content(req)).andExpect(status().isCreated()));
        mvc.perform(get("/api/v1/me/orders").header("Authorization", customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].number", hasItem(order.get("number").asText())));
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header("Authorization", customer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header("Authorization", testUsers.bearer(Role.CUSTOMER)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header(TOKEN, "wrong"))
                .andExpect(status().isNotFound());
    }
}
