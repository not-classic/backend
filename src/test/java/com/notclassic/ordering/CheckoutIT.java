package com.notclassic.ordering;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.ordering.application.OrderService;
import com.notclassic.payment.infrastructure.FakePaymentGateway;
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
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Parcours d'achat complet sur les données de démo : devis, commande, paiement simulé, webhook, stock, back-office. */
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
    FakePaymentGateway fake;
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

    private long ouagaCourier() {
        return jdbc.queryForObject("""
                select m.id from shipping_method m join shipping_zone z on z.id = m.zone_id
                where z.code = 'OUAGADOUGOU' and m.code = 'COURSIER'""", Long.class);
    }

    private String lines(long poloM, int qty) {
        return "[{\"variantId\":" + poloM + ",\"quantity\":" + qty + "}]";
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

    private JsonNode pay(JsonNode order, String method) throws Exception {
        return body(mvc.perform(post("/api/v1/orders/" + order.get("number").asText() + "/payments")
                        .header(TOKEN, order.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"" + method + "\"}"))
                .andExpect(status().isCreated()));
    }

    private ResultActions orderStatus(JsonNode order) throws Exception {
        return mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status")
                .header(TOKEN, order.get("accessToken").asText()));
    }

    @Test
    void quoteRecomputesPricesShippingAndPaymentMethodsByCountry() throws Exception {
        long poloM = variant("NC-POLO-1-WHITE-M");
        long teeL = variant("NC-TSHIRT-4-BLACK-L");
        String lines = "[{\"variantId\":" + poloM + ",\"quantity\":2}]";

        // Les billets ont leur propre parcours
        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON).content("{\"lines\":[{\"ticketTierId\":"
                        + teeTier() + ",\"variantId\":" + teeL + ",\"quantity\":1}],\"country\":\"BF\",\"city\":\"Ouagadougou\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("order.tickets-separate"));

        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + lines + ",\"country\":\"BF\",\"city\":\"ouagadougou\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("XOF"))
                .andExpect(jsonPath("$.lines[0].unitPrice.amount").value(25000))
                .andExpect(jsonPath("$.subtotal.amount").value(50000))
                .andExpect(jsonPath("$.shippingOptions[0].code").value("COURSIER"))
                .andExpect(jsonPath("$.shippingOptions[0].free").value(true)) // offert dès 50 000 F
                .andExpect(jsonPath("$.total.amount").value(50000))
                .andExpect(jsonPath("$.paymentMethods", contains("ORANGE_MONEY", "MOOV_MONEY", "WAVE", "CARD", "CASH_ON_DELIVERY")))
                .andExpect(jsonPath("$.orderable").value(true));

        // International : euros au taux fixe, carte uniquement
        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + lines(poloM, 1) + ",\"country\":\"FR\",\"city\":\"Paris\",\"promoCode\":\"nope\"}"))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.lines[0].unitPrice.amount").value(3811))
                .andExpect(jsonPath("$.shippingOptions[0].fee.amount").value(3500))
                .andExpect(jsonPath("$.promo.valid").value(false))
                .andExpect(jsonPath("$.promo.rejection").value("UNKNOWN"))
                .andExpect(jsonPath("$.paymentMethods", contains("CARD")));

        // Indisponibilités signalées ligne par ligne (devis), refusées à la commande
        long soldOut = variant("NC-POLO-1-WHITE-XXL");
        mvc.perform(post("/api/v1/checkout/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + lines(soldOut, 1) + ",\"country\":\"BF\",\"city\":\"Bobo-Dioulasso\"}"))
                .andExpect(jsonPath("$.lines[0].issue").value("SOLD_OUT"))
                .andExpect(jsonPath("$.shippingOptions[0].code").value("TRANSPORT"))
                .andExpect(jsonPath("$.paymentMethods", contains("ORANGE_MONEY", "MOOV_MONEY", "WAVE", "CARD")))
                .andExpect(jsonPath("$.orderable").value(false));
        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"lines":%s,"email":"a@b.bf","phone":"+22670000000","shippingMethodId":%d,
                         "address":{"fullName":"A","line1":"B","city":"Ouagadougou","country":"BF"}}"""
                        .formatted(lines(soldOut, 1), ouagaCourier())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("stock.insufficient"));
    }

    @Test
    void mobileMoneyPaymentThroughSignedWebhookCommitsStockAndTickets() throws Exception {
        long poloM = variant("NC-POLO-1-WHITE-M");
        long teeL = variant("NC-TSHIRT-4-BLACK-L");
        int[] poloBefore = stock(poloM);
        int[] teeBefore = stock(teeL);

        JsonNode order = createOrder("[{\"variantId\":" + poloM + ",\"quantity\":2},{\"variantId\":" + teeL
                + ",\"quantity\":1}]", "Ouagadougou", ouagaCourier(), null);
        assertThat(order.get("number").asText()).matches("^NC-\\d{8}-[A-Z0-9]{4}$");
        long expected = 50000 + jdbc.queryForObject("select coalesce(v.price_override_minor, p.base_price_minor) from product_variant v "
                + "join product p on p.id = v.product_id where v.id = ?", Long.class, teeL);
        assertThat(order.at("/total/amount").asLong()).isEqualTo(expected);
        assertThat(stock(poloM)[1]).isEqualTo(poloBefore[1] + 2); // réservé 15 min
        assertThat(stock(teeL)[1]).isEqualTo(teeBefore[1] + 1);

        // Accès invité : sans le bon jeton, la commande « n'existe pas »
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header(TOKEN, "wrong"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/orders/" + order.get("number").asText() + "/payments")
                        .header(TOKEN, order.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"BITCOIN\"}"))
                .andExpect(status().isUnprocessableEntity());

        // 1re tentative refusée, 2e acceptée
        JsonNode declined = pay(order, "ORANGE_MONEY");
        String declinedRef = declined.get("paymentUrl").asText().replaceAll("^.*/simulateur/", "");
        mvc.perform(post("/api/v1/dev/fake-payments/" + declinedRef + "/decline")).andExpect(status().isOk());
        orderStatus(order).andExpect(jsonPath("$.orderStatus").value("EN_ATTENTE_PAIEMENT"))
                .andExpect(jsonPath("$.paymentStatus").value("ECHOUE"));

        JsonNode started = pay(order, "MOOV_MONEY");
        assertThat(started.get("paymentUrl").asText()).contains("/paiement/simulateur/FAKE-");
        String ref = started.get("paymentUrl").asText().replaceAll("^.*/simulateur/", "");

        // Signature invalide : refusée, rien ne change
        mvc.perform(post("/api/v1/webhooks/payments/fake").contentType(MediaType.APPLICATION_JSON)
                        .header(FakePaymentGateway.SIGNATURE_HEADER, "00").content("{\"reference\":\"" + ref + "\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/dev/fake-payments/" + ref + "/approve")).andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("SUCCEEDED"));
        orderStatus(order).andExpect(jsonPath("$.orderStatus").value("PAYEE"))
                .andExpect(jsonPath("$.paymentStatus").value("CONFIRME"));

        // Webhook rejoué (même notification signée) : idempotent
        String replay = "{\"reference\":\"" + ref + "\",\"event\":\"payment.updated\"}";
        mvc.perform(post("/api/v1/webhooks/payments/fake").contentType(MediaType.APPLICATION_JSON)
                        .header(FakePaymentGateway.SIGNATURE_HEADER, fake.sign(replay)).content(replay))
                .andExpect(status().isOk());

        assertThat(stock(poloM)).containsExactly(poloBefore[0] - 2, poloBefore[1]);
        assertThat(stock(teeL)).containsExactly(teeBefore[0] - 1, teeBefore[1]);
        assertThat(jdbc.queryForObject("select count(*) from payment p join customer_order o on o.id = p.order_id "
                + "where o.number = ? and p.status = 'CONFIRME'", Integer.class, order.get("number").asText())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from stock_movement m join customer_order o on o.id = m.order_id "
                + "where o.number = ? and m.reason = 'SALE'", Integer.class, order.get("number").asText())).isEqualTo(2);

        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/confirmation").header(TOKEN, order.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("awa@test.bf"))
                .andExpect(jsonPath("$.kind").value("MERCHANDISE"))
                .andExpect(jsonPath("$.items[1].sizeLabel").value("L"))
                .andExpect(jsonPath("$.whatsappUrl").value(containsString("whatsapp")));

        // Payée : un nouveau paiement est refusé
        mvc.perform(post("/api/v1/orders/" + order.get("number").asText() + "/payments").header(TOKEN, order.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"CARD\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void cashOnDeliveryIsConfirmedAtOnceAndCollectedOnDelivery() throws Exception {
        long poloL = variant("NC-POLO-1-WHITE-L");
        int[] before = stock(poloL);
        String admin = testUsers.bearer(Role.ADMIN);
        mvc.perform(post("/api/v1/admin/promo-codes").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"cod-test-10\",\"type\":\"PERCENTAGE\",\"value\":10,\"maxUses\":5}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value("COD-TEST-10"));

        JsonNode order = createOrder(lines(poloL, 1), "Ouagadougou", ouagaCourier(), "cod-test-10");
        // 25 000 − 10 % + coursier 1 500 (pas offert sous 50 000)
        assertThat(order.at("/total/amount").asLong()).isEqualTo(25000 - 2500 + 1500);
        JsonNode started = pay(order, "CASH_ON_DELIVERY");
        assertThat(started.get("orderStatus").asText()).isEqualTo("CONFIRMEE");
        assertThat(stock(poloL)).containsExactly(before[0] - 1, before[1]);
        assertThat(jdbc.queryForObject("select used_count from promo_code where code = 'COD-TEST-10'", Integer.class)).isEqualTo(1);

        long id = jdbc.queryForObject("select id from customer_order where number = ?", Long.class, order.get("number").asText());
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAYEE\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"LIVREE\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"EXPEDIEE\",\"note\":\"Coursier Issa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shipment.status").value("SHIPPED"))
                .andExpect(jsonPath("$.nextStates", contains("LIVREE")));
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"LIVREE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").value(containsString("Coursier Issa")));
        mvc.perform(get("/api/v1/admin/orders/" + id + "/payments").header("Authorization", admin))
                .andExpect(jsonPath("$[0].method").value("CASH_ON_DELIVERY"))
                .andExpect(jsonPath("$[0].status").value("CONFIRME"));
        mvc.perform(get("/api/v1/admin/orders").param("q", order.get("number").asText()).header("Authorization", admin))
                .andExpect(jsonPath("$.content[0].status").value("LIVREE"));

        // Hors Ouagadougou : pas de paiement à la livraison
        long transport = jdbc.queryForObject("select m.id from shipping_method m join shipping_zone z on z.id = m.zone_id "
                + "where z.code = 'BURKINA'", Long.class);
        JsonNode bobo = createOrder(lines(poloL, 1), "Bobo-Dioulasso", transport, null);
        mvc.perform(post("/api/v1/orders/" + bobo.get("number").asText() + "/payments").header(TOKEN, bobo.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"CASH_ON_DELIVERY\"}"))
                .andExpect(status().isUnprocessableEntity());
        // Le coursier de Ouagadougou n'est pas proposé à Bobo-Dioulasso
        mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"lines":%s,"email":"a@b.bf","phone":"+22670000000","shippingMethodId":%d,
                         "address":{"fullName":"A","line1":"B","city":"Bobo-Dioulasso","country":"BF"}}"""
                        .formatted(lines(poloL, 1), ouagaCourier())))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void expiredReservationIsReleasedAndPendingPaymentExpires() throws Exception {
        long teeS = variant("NC-TSHIRT-4-BLACK-S");
        int[] before = stock(teeS);
        JsonNode order = createOrder(lines(teeS, 3), "Ouagadougou", ouagaCourier(), null);
        pay(order, "CARD");
        assertThat(stock(teeS)[1]).isEqualTo(before[1] + 3);

        String number = order.get("number").asText();
        jdbc.update("update customer_order set reservation_expires_at = now() - interval '1 minute' where number = ?", number);
        long id = jdbc.queryForObject("select id from customer_order where number = ?", Long.class, number);
        assertThat(orderService.expiredReservations()).contains(id);
        assertThat(orderService.expire(id)).isTrue();
        assertThat(orderService.expire(id)).isFalse(); // idempotent

        assertThat(stock(teeS)).containsExactly(before[0], before[1]);
        orderStatus(order).andExpect(jsonPath("$.orderStatus").value("ANNULEE"))
                .andExpect(jsonPath("$.paymentStatus").value("EXPIRE"));
        mvc.perform(post("/api/v1/orders/" + number + "/payments").header(TOKEN, order.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"CARD\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void signedInCustomerSeesTheirOrders() throws Exception {
        String customer = testUsers.bearer(Role.CUSTOMER);
        long teeM = variant("NC-TSHIRT-4-BLACK-M");
        String req = """
                {"lines":%s,"email":"client@test.bf","phone":"+22670000000","shippingMethodId":%d,
                 "address":{"fullName":"Client","line1":"Rue 1","city":"Ouagadougou","country":"BF"}}"""
                .formatted(lines(teeM, 1), ouagaCourier());
        JsonNode order = body(mvc.perform(post("/api/v1/orders").header("Authorization", customer)
                .contentType(MediaType.APPLICATION_JSON).content(req)).andExpect(status().isCreated()));
        mvc.perform(get("/api/v1/me/orders").header("Authorization", customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].number", hasItem(order.get("number").asText())));
        // Propriétaire connecté : accès sans jeton
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header("Authorization", customer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/status").header("Authorization", testUsers.bearer(Role.CUSTOMER)))
                .andExpect(status().isNotFound());
    }
}
