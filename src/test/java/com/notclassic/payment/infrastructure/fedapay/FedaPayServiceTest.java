package com.notclassic.payment.infrastructure.fedapay;

import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Client FedaPay contre un serveur HTTP simulé : requêtes exactes envoyées, réponses interprétées. */
class FedaPayServiceTest {

    private static final String BASE = "https://sandbox-api.fedapay.com/v1";

    private MockRestServiceServer server;
    private FedaPayService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new FedaPayService(new FedaPayProperties(BASE, "sk_sandbox_test", "", "http://localhost:8080/api/payments/callback"), builder);
    }

    private static FedaPayService.OrderPayment order(Money amount) {
        return new FedaPayService.OrderPayment("NC-20261209-ABCD", amount, "Awa Ouédraogo Kaboré", "awa@test.bf", "+22670112233");
    }

    @Test
    void createPaymentCreatesTheTransactionThenItsPaymentLink() {
        server.expect(requestTo(BASE + "/transactions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk_sandbox_test"))
                .andExpect(jsonPath("$.amount").value(26500))
                .andExpect(jsonPath("$.currency.iso").value("XOF"))
                .andExpect(jsonPath("$.description").value("Commande NC-20261209-ABCD — NOT CLASSIC"))
                .andExpect(jsonPath("$.callback_url").value("http://localhost:8080/api/payments/callback"))
                .andExpect(jsonPath("$.customer.firstname").value("Awa"))
                .andExpect(jsonPath("$.customer.lastname").value("Ouédraogo Kaboré"))
                .andExpect(jsonPath("$.customer.email").value("awa@test.bf"))
                .andExpect(jsonPath("$.customer.phone_number.number").value("+22670112233"))
                .andExpect(jsonPath("$.customer.phone_number.country").value("bf"))
                .andRespond(withSuccess("{\"v1/transaction\":{\"id\":4321,\"status\":\"pending\",\"amount\":26500}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/transactions/4321/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk_sandbox_test"))
                .andRespond(withSuccess("{\"token\":\"tok_1\",\"url\":\"https://sandbox-process.fedapay.com/tok_1\"}", MediaType.APPLICATION_JSON));

        FedaPayService.CreatedPayment created = service.createPayment(order(Money.xof(26500)));

        assertThat(created.transactionId()).isEqualTo(4321L);
        assertThat(created.paymentUrl()).isEqualTo("https://sandbox-process.fedapay.com/tok_1");
        server.verify();
    }

    @Test
    void transactionStatusComesFromFedaPay() {
        server.expect(requestTo(BASE + "/transactions/4321"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer sk_sandbox_test"))
                .andRespond(withSuccess("{\"v1/transaction\":{\"id\":4321,\"status\":\"approved\",\"amount\":26500}}", MediaType.APPLICATION_JSON));

        FedaPayService.TransactionStatus status = service.getTransactionStatus(4321L);

        assertThat(status.status()).isEqualTo("approved");
        assertThat(status.amount()).isEqualTo(26500);
        server.verify();
    }

    @Test
    void refusalsAndMisconfigurationBecomeServiceUnavailable() {
        server.expect(requestTo(BASE + "/transactions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("{\"message\":\"Invalid API key\"}").contentType(MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.createPayment(order(Money.xof(1000))))
                .isInstanceOf(ApiException.class).hasMessageContaining("HTTP 401");

        assertThatThrownBy(() -> service.createPayment(order(Money.of(1000, CurrencyCode.EUR))))
                .isInstanceOf(ApiException.class).hasMessageContaining("XOF");

        FedaPayService unconfigured = new FedaPayService(new FedaPayProperties(BASE, " ", null, null), RestClient.builder());
        assertThatThrownBy(() -> unconfigured.getTransactionStatus(1L))
                .isInstanceOf(ApiException.class).hasMessageContaining("FEDAPAY_SECRET_KEY");
    }

    @Test
    void namesAreSplitForFedaPay() {
        assertThat(FedaPayService.splitName("Issa")).containsExactly("Issa", "Issa");
        assertThat(FedaPayService.splitName("  Issa   Kaboré ")).containsExactly("Issa", "Kaboré");
        assertThat(FedaPayService.splitName(null)).containsExactly("Client", "NOT CLASSIC");
    }
}
