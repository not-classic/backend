package com.notclassic.payment.api;

import com.notclassic.ordering.api.OrderController;
import com.notclassic.payment.application.PaymentAdminService;
import com.notclassic.payment.application.PaymentService;
import com.notclassic.payment.application.PaymentService.PaymentState;
import com.notclassic.payment.application.PaymentService.Started;
import com.notclassic.shared.api.PageResponse;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Payments")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService payments;
    private final PaymentAdminService admin;

    public record StartRequest(@NotBlank String method) {
    }

    @Operation(summary = "Choose the payment: cash on delivery (items) or Mobile Money transfer (tickets), validated later by an admin")
    @PostMapping("/orders/{number}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public Started start(@PathVariable String number, @Valid @RequestBody StartRequest request,
                         @RequestHeader(value = OrderController.TOKEN_HEADER, required = false) String token) {
        return payments.start(number, token, request.method());
    }

    @Operation(summary = "Order and payment status")
    @GetMapping("/orders/{number}/status")
    public PaymentState status(@PathVariable String number,
                               @RequestHeader(value = OrderController.TOKEN_HEADER, required = false) String token) {
        return payments.state(number, token);
    }

    // ---------- Back-office ----------

    @Tag(name = "Admin — Payments")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/payments")
    public PageResponse<PaymentAdminService.PaymentDto> list(@RequestParam(defaultValue = "0") int page,
                                                             @RequestParam(defaultValue = "25") int size) {
        return admin.list(PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100)));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @GetMapping("/admin/orders/{orderId}/payments")
    public List<PaymentAdminService.PaymentDto> forOrder(@PathVariable Long orderId) {
        return admin.forOrder(orderId);
    }

    @Operation(summary = "Payment received (cash collected at delivery, Mobile Money transfer received): order becomes paid; tickets become valid")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    @PostMapping("/admin/orders/{orderId}/payment-received")
    public PaymentAdminService.PaymentDto paymentReceived(@PathVariable Long orderId) {
        return PaymentAdminService.toDto(payments.markReceived(orderId));
    }
}
