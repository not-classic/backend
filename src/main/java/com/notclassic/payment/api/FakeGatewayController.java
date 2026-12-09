package com.notclassic.payment.api;

import com.notclassic.payment.application.PaymentService;
import com.notclassic.payment.infrastructure.FakePaymentGateway;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * « Page de paiement » du prestataire simulé (dev / test uniquement, absent en prod).
 * Valider ou refuser envoie au webhook une notification signée, exactement comme un vrai prestataire.
 */
@Tag(name = "Dev — Fake payment gateway")
@Profile("!prod")
@RestController
@RequestMapping("/api/v1/dev/fake-payments")
@RequiredArgsConstructor
public class FakeGatewayController {

    private final FakePaymentGateway gateway;
    private final PaymentService payments;

    public record FakeTransactionDto(String reference, String orderNumber, MoneyDto amount, String method,
                                     String returnUrl, String outcome) {
    }

    @GetMapping("/{reference}")
    public FakeTransactionDto get(@PathVariable String reference) {
        return gateway.find(reference).map(t -> new FakeTransactionDto(t.reference(), t.orderNumber(),
                        MoneyDto.from(t.amount()), t.method(), t.returnUrl(), t.outcome().name()))
                .orElseThrow(FakeGatewayController::notFound);
    }

    @Operation(summary = "Simulate the customer approving or declining the payment")
    @PostMapping("/{reference}/{decision}")
    public FakeTransactionDto decide(@PathVariable String reference, @PathVariable String decision) {
        boolean approved = switch (decision) {
            case "approve" -> true;
            case "decline" -> false;
            default -> throw ApiException.badRequest("fake.invalid-decision", "Use approve or decline.");
        };
        FakePaymentGateway.SignedNotification n = gateway.complete(reference, approved)
                .orElseThrow(() -> ApiException.conflict("fake.already-completed", "This simulated payment is already completed."));
        payments.handleWebhook(FakePaymentGateway.PROVIDER, n.body(), Map.of(FakePaymentGateway.SIGNATURE_HEADER, n.signature()));
        return get(reference);
    }

    private static ApiException notFound() {
        return ApiException.notFound("fake.not-found", "Simulated payment not found (the API may have restarted).");
    }
}
