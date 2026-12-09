package com.notclassic.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.notclassic.ordering.application.OrderService;
import com.notclassic.security.domain.Role;
import com.notclassic.support.AbstractDemoIntegrationTest;
import com.notclassic.support.TestUsers;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Billets : réservation (QR de réservation), transfert Mobile Money validé à la main par l'admin, billets alors
 * valables, e-mails, contrôle à l'entrée, annulation des réservations non payées.
 */
@Import(TestUsers.class)
class TicketsIT extends AbstractDemoIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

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

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long tier(int position) {
        return jdbc.queryForObject("""
                select t.id from event_ticket_tier t join event e on e.id = t.event_id
                where e.slug = 'not-classic-night-ouaga' and t.position = ?""", Long.class, position);
    }

    private long teeM() {
        return jdbc.queryForObject("select id from product_variant where sku = 'NC-TSHIRT-4-BLACK-M'", Long.class);
    }

    private String ticketLines() {
        return "[{\"ticketTierId\":" + tier(1) + ",\"variantId\":" + teeM() + ",\"quantity\":2}]";
    }

    private JsonNode orderTickets(String authorization, String email) throws Exception {
        var req = post("/api/v1/orders/tickets").contentType(MediaType.APPLICATION_JSON).content("""
                {"lines":%s,"fullName":"Issa Kaboré","email":"%s","phone":"+226 70 12 34 56","country":"BF","locale":"fr"}"""
                .formatted(ticketLines(), email));
        if (authorization != null) {
            req = req.header("Authorization", authorization);
        }
        return body(mvc.perform(req).andExpect(status().isCreated()));
    }

    private ResultActions reserve(JsonNode order) throws Exception {
        return mvc.perform(post("/api/v1/orders/" + order.get("number").asText() + "/payments")
                .header(TOKEN, order.get("accessToken").asText())
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"MOBILE_MONEY_TRANSFER\"}"));
    }

    private JsonNode verify(String staff, String input) throws Exception {
        return body(mvc.perform(post("/api/v1/admin/tickets/verify").header("Authorization", staff)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("input", input))))
                .andExpect(status().isOk()));
    }

    private long id(JsonNode order) {
        return jdbc.queryForObject("select id from customer_order where number = ?", Long.class, order.get("number").asText());
    }

    private static Optional<MimeMessage> mailTo(String address, String subjectStart) {
        return Arrays.stream(smtp.getReceivedMessages()).filter(m -> {
            try {
                return GreenMailUtil.getAddressList(m.getAllRecipients()).contains(address) && m.getSubject().startsWith(subjectStart);
            } catch (MessagingException e) {
                return false;
            }
        }).findFirst();
    }

    @Test
    void ticketCheckoutIsSeparateAndPaidByMobileMoneyTransfer() throws Exception {
        mvc.perform(post("/api/v1/checkout/tickets/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":" + ticketLines() + ",\"country\":\"BF\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.amount").value(44000))
                .andExpect(jsonPath("$.shippingOptions", hasSize(0)))
                .andExpect(jsonPath("$.paymentMethods", contains("MOBILE_MONEY_TRANSFER")))
                .andExpect(jsonPath("$.orderable").value(true));
        mvc.perform(post("/api/v1/checkout/tickets/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"variantId\":" + teeM() + ",\"quantity\":1}],\"country\":\"BF\"}"))
                .andExpect(status().isUnprocessableEntity());

        JsonNode order = orderTickets(null, "visitor@test.bf");
        mvc.perform(post("/api/v1/orders/" + order.get("number").asText() + "/payments").header(TOKEN, order.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"CASH_ON_DELIVERY\"}"))
                .andExpect(status().isUnprocessableEntity());
        // Avant la réservation : aucun billet
        mvc.perform(get("/api/v1/orders/" + order.get("number").asText() + "/tickets").header(TOKEN, order.get("accessToken").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void reservationQrBecomesAValidTicketOnceTheAdminValidatesThePayment() throws Exception {
        String customer = testUsers.bearer(Role.CUSTOMER);
        JsonNode order = orderTickets(customer, "issa@test.bf");
        String number = order.get("number").asText();
        String token = order.get("accessToken").asText();
        reserve(order).andExpect(status().isCreated()).andExpect(jsonPath("$.orderStatus").value("CONFIRMEE"));

        // Réservation : QR émis mais billets RÉSERVÉS, instructions de paiement
        JsonNode tickets = body(mvc.perform(get("/api/v1/orders/" + number + "/tickets").header(TOKEN, token))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].status").value("RESERVED"))
                .andExpect(jsonPath("$[0].code").value(matchesPattern("^NCT-[A-Z0-9]{4}-[A-Z0-9]{4}$")))
                .andExpect(jsonPath("$[0].qrImage").value(startsWith("data:image/png;base64,")))
                .andExpect(jsonPath("$[0].includedItem").value("Essential Tee — Noir · M")));
        mvc.perform(get("/api/v1/orders/" + number + "/confirmation").header(TOKEN, token))
                .andExpect(jsonPath("$.kind").value("TICKETS"))
                .andExpect(jsonPath("$.transfer.number").value("+226 64 28 72 23"))
                .andExpect(jsonPath("$.transfer.whatsappUrl").value(startsWith("https://wa.me/22664287223?text=")))
                .andExpect(jsonPath("$.transfer.deadline").exists());
        mvc.perform(get("/api/v1/me/tickets").header("Authorization", customer))
                .andExpect(jsonPath("$[*].code", hasItem(tickets.get(0).get("code").asText())));
        String code = tickets.get(0).get("code").asText();
        String qr = tickets.get(0).get("qrPayload").asText();

        // E-mails : réservation au client (QR + instructions), alerte à l'équipe
        assertThat(smtp.waitForIncomingEmail(15_000, 2)).isTrue();
        MimeMessage reservation = mailTo("issa@test.bf", "Réservation " + number).orElseThrow();
        assertThat(GreenMailUtil.getWholeMessage(reservation)).contains(code).contains("+226 64 28 72 23").contains("wa.me/22664287223");
        assertThat(mailTo("admin@notclassic.local", "Nouvelle commande " + number)).isPresent();

        // Entrée refusée tant que le paiement n'est pas validé
        String staff = testUsers.bearer(Role.OPERATOR);
        assertThat(verify(staff, qr).get("result").asText()).isEqualTo("RESERVED");
        mvc.perform(post("/api/v1/admin/tickets/check-in").header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"input\":\"" + code + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("tickets.not-paid"));

        // Preuve reçue par WhatsApp : l'admin valide le paiement → billets valables, e-mail des billets
        long id = id(order);
        mvc.perform(post("/api/v1/admin/orders/" + id + "/payment-received").header("Authorization", staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("MOBILE_MONEY_TRANSFER"))
                .andExpect(jsonPath("$.status").value("CONFIRME"));
        mvc.perform(get("/api/v1/orders/" + number + "/tickets").header(TOKEN, token))
                .andExpect(jsonPath("$[0].status").value("VALID"))
                .andExpect(jsonPath("$[0].code").value(code)); // même QR
        mvc.perform(get("/api/v1/orders/" + number + "/confirmation").header(TOKEN, token))
                .andExpect(jsonPath("$.status").value("PAYEE"))
                .andExpect(jsonPath("$.transfer").doesNotExist());
        assertThat(smtp.waitForIncomingEmail(15_000, 3)).isTrue();
        assertThat(mailTo("issa@test.bf", "Tes billets — NOT CLASSIC Night")).isPresent();

        // Contrôle : QR valide, entrée unique, QR falsifié, inconnu
        JsonNode viaQr = verify(staff, qr);
        assertThat(viaQr.get("result").asText()).isEqualTo("VALID");
        assertThat(viaQr.get("signedQr").asBoolean()).isTrue();
        assertThat(verify(staff, qr.substring(0, qr.lastIndexOf(':') + 1) + "AAAAAAAAAAAAAAAAAAAAAA").get("result").asText()).isEqualTo("FORGED");
        assertThat(verify(staff, "NCT-ZZZZ-ZZZZ").get("result").asText()).isEqualTo("UNKNOWN");
        mvc.perform(post("/api/v1/admin/tickets/check-in").header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"input\":\"" + qr + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("CHECKED_IN"));
        mvc.perform(post("/api/v1/admin/tickets/check-in").header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"input\":\"" + code + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("tickets.already-used"));

        // Clients : pas d'accès au contrôle ; une commande de billets ne s'expédie pas ; remboursement
        mvc.perform(post("/api/v1/admin/tickets/verify").header("Authorization", customer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"input\":\"" + code + "\"}"))
                .andExpect(status().isForbidden());
        String admin = testUsers.bearer(Role.ADMIN);
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"EXPEDIEE\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/v1/admin/orders/" + id + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REMBOURSEE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("TICKETS"));
        assertThat(verify(staff, tickets.get(1).get("code").asText()).get("result").asText()).isEqualTo("CANCELLED");
    }

    @Test
    void unpaidReservationIsCancelledAfterTheDeadlineAndFreesTheSeats() throws Exception {
        long tierId = tier(1);
        int soldBefore = jdbc.queryForObject("select sold_quantity from event_ticket_tier where id = ?", Integer.class, tierId);
        JsonNode order = orderTickets(null, "late@test.bf");
        reserve(order).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("select sold_quantity from event_ticket_tier where id = ?", Integer.class, tierId))
                .isEqualTo(soldBefore + 2);

        long id = id(order);
        assertThat(orderService.unpaidTicketReservations()).doesNotContain(id);
        jdbc.update("update customer_order set created_at = now() - interval '49 hours' where id = ?", id);
        assertThat(orderService.unpaidTicketReservations()).contains(id);
        assertThat(orderService.expireTicketReservation(id)).isTrue();

        assertThat(jdbc.queryForObject("select status from customer_order where id = ?", String.class, id)).isEqualTo("ANNULEE");
        assertThat(jdbc.queryForObject("select sold_quantity from event_ticket_tier where id = ?", Integer.class, tierId))
                .isEqualTo(soldBefore);
        assertThat(jdbc.queryForList("select distinct status from ticket where order_id = ?", String.class, id))
                .containsExactly("CANCELLED");
        assertThat(jdbc.queryForObject("select status from payment where order_id = ?", String.class, id)).isEqualTo("EXPIRE");
        mvc.perform(post("/api/v1/admin/orders/" + id + "/payment-received").header("Authorization", testUsers.bearer(Role.ADMIN)))
                .andExpect(status().isConflict());
    }
}
