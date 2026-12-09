package com.notclassic.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.payment.infrastructure.fedapay.FedaPayService;
import com.notclassic.payment.infrastructure.fedapay.FedaPaySignature;
import com.notclassic.support.AbstractDemoIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Paiement FedaPay de bout en bout, l'API FedaPay étant simulée : init, webhook signé (approved, declined, canceled),
 * double vérification du statut, idempotence, retour du client. Mobile Money du site routé vers FedaPay.
 */
@TestPropertySource(properties = "notclassic.payment.mobile-money-provider=fedapay")
class FedaPayPaymentIT extends AbstractDemoIntegrationTest {

    private static final String SECRET = "whsec_test"; // fedapay.webhook-secret du profil test

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @MockitoBean
    FedaPayService fedaPay;

    private final ObjectMapper json = new ObjectMapper();

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    /** Commande d'un polo (25 000) livrée par coursier à Ouagadougou (1 500) : 26 500 XOF. */
    private JsonNode order(String sku) throws Exception {
        long variant = jdbc.queryForObject("select id from product_variant where sku = ?", Long.class, sku);
        long method = jdbc.queryForObject("select m.id from shipping_method m join shipping_zone z on z.id = m.zone_id "
                + "where z.code = 'OUAGADOUGOU'", Long.class);
        return body(mvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"lines":[{"variantId":%d,"quantity":1}],"email":"awa@test.bf","phone":"+226 70 11 22 33",
                         "address":{"fullName":"Awa Ouédraogo","line1":"Ouaga 2000","city":"Ouagadougou","country":"BF"},
                         "shippingMethodId":%d}""".formatted(variant, method)))
                .andExpect(status().isCreated()));
    }

    private ResultActions init(JsonNode order, String method) throws Exception {
        return mvc.perform(post("/api/payments/init").header("X-Order-Token", order.get("accessToken").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderNumber\":\"" + order.get("number").asText() + "\",\"method\":\"" + method + "\"}"));
    }

    private ResultActions webhook(String event, long transactionId, boolean signed) throws Exception {
        String payload = "{\"name\":\"" + event + "\",\"entity\":{\"id\":" + transactionId + ",\"status\":\"ignored-by-server\"}}";
        long t = Instant.now().getEpochSecond();
        String signature = signed ? "t=" + t + ",s=" + FedaPaySignature.hmacHex(SECRET, t + "." + payload) : "t=" + t + ",s=deadbeef";
        return mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON)
                .header("X-FedaPay-Signature", signature).content(payload));
    }

    private String orderStatus(JsonNode order) {
        return jdbc.queryForObject("select status from customer_order where number = ?", String.class, order.get("number").asText());
    }

    private String paymentStatus(long transactionId) {
        return jdbc.queryForObject("select status from payment where provider = 'fedapay' and provider_reference = ?",
                String.class, String.valueOf(transactionId));
    }

    private void fedaPaySays(long id, String status, long amount) {
        when(fedaPay.getTransactionStatus(id)).thenReturn(new FedaPayService.TransactionStatus(id, status, amount, "{}"));
    }

    @Test
    void approvedPaymentIsDoubleCheckedThenMarksTheOrderPaidOnce() throws Exception {
        int[] stockBefore = jdbc.queryForObject("select stock_quantity, reserved_quantity from product_variant where sku = 'NC-POLO-1-WHITE-M'",
                (rs, i) -> new int[]{rs.getInt(1), rs.getInt(2)});
        JsonNode order = order("NC-POLO-1-WHITE-M");
        when(fedaPay.createPayment(any())).thenReturn(new FedaPayService.CreatedPayment(9001L, "https://sandbox-process.fedapay.com/tok_9001"));

        init(order, "WAVE").andExpect(status().isUnprocessableEntity()); // Wave désactivé par défaut (pas d'encaissement Wave au Burkina chez FedaPay)
        init(order, "MOOV_MONEY").andExpect(status().isCreated())
                .andExpect(jsonPath("$.fedaPayTransactionId").value(9001))
                .andExpect(jsonPath("$.paymentUrl").value("https://sandbox-process.fedapay.com/tok_9001"))
                .andExpect(jsonPath("$.status").value("PENDING"));
        verify(fedaPay).createPayment(eq(new FedaPayService.OrderPayment(order.get("number").asText(),
                com.notclassic.shared.domain.Money.xof(26500), "Awa Ouédraogo", "awa@test.bf", "+22670112233")));
        assertThat(paymentStatus(9001)).isEqualTo("EN_ATTENTE");
        assertThat(jdbc.queryForObject("select method from payment where provider_reference = '9001'", String.class)).isEqualTo("MOOV_MONEY");

        // Signature invalide : refusée, aucune vérification lancée
        webhook("transaction.approved", 9001, false).andExpect(status().isUnauthorized());
        verify(fedaPay, never()).getTransactionStatus(9001L);

        // Webhook « approved » mais FedaPay dit encore pending : on ne croit pas le webhook
        fedaPaySays(9001, "pending", 26500);
        webhook("transaction.approved", 9001, true).andExpect(status().isOk());
        assertThat(orderStatus(order)).isEqualTo("EN_ATTENTE_PAIEMENT");

        // Confirmé par FedaPay : commande PAYEE, stock vendu
        fedaPaySays(9001, "approved", 26500);
        webhook("transaction.approved", 9001, true).andExpect(status().isOk()).andExpect(jsonPath("$.received").value(true));
        assertThat(orderStatus(order)).isEqualTo("PAYEE");
        assertThat(paymentStatus(9001)).isEqualTo("CONFIRME");
        int[] stockAfter = jdbc.queryForObject("select stock_quantity, reserved_quantity from product_variant where sku = 'NC-POLO-1-WHITE-M'",
                (rs, i) -> new int[]{rs.getInt(1), rs.getInt(2)});
        assertThat(stockAfter).containsExactly(stockBefore[0] - 1, stockBefore[1]);

        // Idempotence : rejouée, la notification ne refait rien (pas de nouvel appel à FedaPay)
        webhook("transaction.approved", 9001, true).andExpect(status().isOk());
        verify(fedaPay, times(2)).getTransactionStatus(9001L);
        assertThat(jdbc.queryForObject("select stock_quantity from product_variant where sku = 'NC-POLO-1-WHITE-M'", Integer.class))
                .isEqualTo(stockBefore[0] - 1);

        // Payée : plus d'initialisation possible
        init(order, "ORANGE_MONEY").andExpect(status().isConflict());

        // Retour du client : redirection vers sa page de commande
        mvc.perform(get("/api/payments/callback").param("id", "9001").param("status", "approved"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "http://localhost:5173/commande/" + order.get("number").asText()));
    }

    @Test
    void declinedAndCanceledPaymentsLeaveTheOrderPayable() throws Exception {
        JsonNode order = order("NC-POLO-1-WHITE-L");
        String number = order.get("number").asText();
        String token = order.get("accessToken").asText();

        when(fedaPay.createPayment(any())).thenReturn(new FedaPayService.CreatedPayment(9101L, "https://sandbox-process.fedapay.com/a"));
        init(order, "ORANGE_MONEY").andExpect(status().isCreated());
        fedaPaySays(9101, "declined", 26500);
        webhook("transaction.declined", 9101, true).andExpect(status().isOk());
        assertThat(paymentStatus(9101)).isEqualTo("ECHOUE");
        mvc.perform(get("/api/v1/orders/" + number + "/status").header("X-Order-Token", token))
                .andExpect(jsonPath("$.orderStatus").value("EN_ATTENTE_PAIEMENT"))
                .andExpect(jsonPath("$.failureReason").value("DECLINED"));

        when(fedaPay.createPayment(any())).thenReturn(new FedaPayService.CreatedPayment(9102L, "https://sandbox-process.fedapay.com/b"));
        init(order, "MOOV_MONEY").andExpect(status().isCreated());
        fedaPaySays(9102, "canceled", 26500);
        webhook("transaction.canceled", 9102, true).andExpect(status().isOk());
        assertThat(paymentStatus(9102)).isEqualTo("ANNULE");
        mvc.perform(get("/api/v1/orders/" + number + "/status").header("X-Order-Token", token))
                .andExpect(jsonPath("$.paymentStatus").value("ANNULE"))
                .andExpect(jsonPath("$.failureReason").value("CANCELED"));

        // Montant différent chez FedaPay : jamais payée
        when(fedaPay.createPayment(any())).thenReturn(new FedaPayService.CreatedPayment(9103L, "https://sandbox-process.fedapay.com/c"));
        init(order, "ORANGE_MONEY").andExpect(status().isCreated());
        fedaPaySays(9103, "approved", 100);
        webhook("transaction.approved", 9103, true).andExpect(status().isOk());
        assertThat(paymentStatus(9103)).isEqualTo("ECHOUE");
        assertThat(orderStatus(order)).isEqualTo("EN_ATTENTE_PAIEMENT");

        // Le moyen de paiement du site passe aussi par FedaPay (routage Mobile Money)
        when(fedaPay.createPayment(any())).thenReturn(new FedaPayService.CreatedPayment(9104L, "https://sandbox-process.fedapay.com/d"));
        mvc.perform(post("/api/v1/orders/" + number + "/payments").header("X-Order-Token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"ORANGE_MONEY\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentUrl").value("https://sandbox-process.fedapay.com/d"));
        fedaPaySays(9104, "approved", 26500);
        mvc.perform(get("/api/payments/callback").param("id", "9104"))
                .andExpect(status().isFound());
        assertThat(orderStatus(order)).isEqualTo("PAYEE");
    }

    /** Paiement fait dans le widget, sans webhook ni retour navigateur : le suivi de la commande le constate. */
    @Test
    void orderStatusPollingRechecksFedaPayWhenNoWebhookArrives() throws Exception {
        JsonNode order = order("NC-TSHIRT-4-BLACK-XS");
        String number = order.get("number").asText();
        String token = order.get("accessToken").asText();
        when(fedaPay.createPayment(any())).thenReturn(new FedaPayService.CreatedPayment(9201L, "https://sandbox-process.fedapay.com/w"));
        mvc.perform(post("/api/v1/orders/" + number + "/payments").header("X-Order-Token", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"ORANGE_MONEY\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("fedapay"))
                .andExpect(jsonPath("$.providerReference").value("9201"));

        fedaPaySays(9201, "pending", 0);
        mvc.perform(get("/api/v1/orders/" + number + "/status").header("X-Order-Token", token))
                .andExpect(jsonPath("$.orderStatus").value("EN_ATTENTE_PAIEMENT"));

        long expected = jdbc.queryForObject("select total_minor from customer_order where number = ?", Long.class, number);
        fedaPaySays(9201, "approved", expected);
        // Revérification limitée à une toutes les 5 s par paiement
        mvc.perform(get("/api/v1/orders/" + number + "/status").header("X-Order-Token", token))
                .andExpect(jsonPath("$.orderStatus").value("EN_ATTENTE_PAIEMENT"));
        Thread.sleep(5_200);
        mvc.perform(get("/api/v1/orders/" + number + "/status").header("X-Order-Token", token))
                .andExpect(jsonPath("$.orderStatus").value("PAYEE"))
                .andExpect(jsonPath("$.paymentStatus").value("CONFIRME"));
        verify(fedaPay, times(2)).getTransactionStatus(9201L);
    }

    @Test
    void initRequiresOrderAccessAndUnrelatedEventsAreAcknowledged() throws Exception {
        JsonNode order = order("NC-POLO-1-WHITE-S");
        mvc.perform(post("/api/payments/init").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"" + order.get("number").asText() + "\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/payments/init").header("X-Order-Token", order.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"" + order.get("number").asText() + "\",\"method\":\"CARD\"}"))
                .andExpect(status().isBadRequest());
        webhook("customer.created", 1, true).andExpect(status().isOk());
        webhook("transaction.approved", 424242, true).andExpect(status().isOk()); // transaction inconnue : ignorée
        mvc.perform(get("/api/payments/callback").param("id", "424242"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "http://localhost:5173/"));
    }
}
