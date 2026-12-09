package com.notclassic.payment.api;

import com.notclassic.ordering.api.OrderController;
import com.notclassic.payment.application.PaymentProperties;
import com.notclassic.payment.application.PaymentService;
import com.notclassic.payment.domain.Payment;
import com.notclassic.payment.infrastructure.fedapay.FedaPayGateway;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Paiement FedaPay (Mobile Money Burkina Faso, XOF) : initialisation, webhook signé et idempotent, retour du client.
 * Le même traitement est aussi disponible sous /api/v1/orders/{n}/payments et /api/v1/webhooks/payments/fedapay.
 */
@Tag(name = "Payments — FedaPay")
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class FedaPayController {

    private final PaymentService payments;
    private final PaymentProperties properties;

    /** method : opérateur choisi sur le site (le client peut aussi le choisir sur la page FedaPay). */
    public record InitRequest(@NotBlank String orderNumber,
                              @Pattern(regexp = "^(ORANGE_MONEY|MOOV_MONEY|WAVE)$") String method) {
    }

    public record InitResponse(String orderNumber, Long paymentId, Long fedaPayTransactionId, String paymentUrl,
                               Payment.PublicStatus status) {
    }

    @Operation(summary = "Create the FedaPay transaction for an order and return the hosted payment URL")
    @PostMapping("/init")
    public ResponseEntity<InitResponse> init(@Valid @RequestBody InitRequest request,
                                             @RequestHeader(value = OrderController.TOKEN_HEADER, required = false) String token) {
        PaymentService.Started started = payments.start(request.orderNumber(), token,
                request.method() == null ? "ORANGE_MONEY" : request.method(), FedaPayGateway.PROVIDER);
        return ResponseEntity.status(HttpStatus.CREATED).body(new InitResponse(request.orderNumber(), started.paymentId(),
                Long.valueOf(started.providerReference()), started.paymentUrl(), Payment.PublicStatus.PENDING));
    }

    @Operation(summary = "FedaPay webhook: transaction.approved / declined / canceled (signed, idempotent)")
    @PostMapping("/webhook")
    public Map<String, Boolean> webhook(@RequestBody String body, HttpServletRequest request) {
        Map<String, String> headers = Collections.list(request.getHeaderNames()).stream()
                .collect(Collectors.toMap(h -> h.toLowerCase(Locale.ROOT), request::getHeader, (a, b) -> a));
        payments.handleWebhook(FedaPayGateway.PROVIDER, body, headers);
        return Map.of("received", true);
    }

    /**
     * Retour du client après paiement ({@code callback_url}) : FedaPay ajoute {@code ?id=…&status=…}. Le statut est
     * revérifié auprès de FedaPay, puis le client est redirigé vers la page de suivi de sa commande.
     */
    @Operation(summary = "Customer return from FedaPay: re-checks the transaction, then redirects to the order page")
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(value = "id", required = false) String id) {
        String target = properties.frontendUrl() + "/";
        if (id != null && id.matches("^\\d{1,19}$")) {
            target = payments.reconcileReference(FedaPayGateway.PROVIDER, id)
                    .map(number -> properties.frontendUrl() + "/commande/" + number).orElse(target);
        }
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, URI.create(target).toString()).build();
    }
}
