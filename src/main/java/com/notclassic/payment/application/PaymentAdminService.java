package com.notclassic.payment.application;

import com.notclassic.payment.domain.Payment;
import com.notclassic.payment.infrastructure.PaymentRepository;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shared.api.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Paiements au back-office (EF-39) : tentatives d'une commande, journal global. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentAdminService {

    private final PaymentRepository payments;

    public record PaymentDto(Long id, Long orderId, String method, String provider, String providerReference,
                             MoneyDto amount, String status, String failureReason, Instant createdAt, Instant paidAt) {
    }

    public List<PaymentDto> forOrder(Long orderId) {
        return payments.findAllByOrderIdOrderByCreatedAtDesc(orderId).stream().map(PaymentAdminService::toDto).toList();
    }

    public PageResponse<PaymentDto> list(Pageable pageable) {
        return PageResponse.of(payments.findAllByOrderByCreatedAtDesc(pageable), PaymentAdminService::toDto);
    }

    private static PaymentDto toDto(Payment p) {
        return new PaymentDto(p.getId(), p.getOrderId(), p.getMethod().name(), p.getProvider(), p.getProviderReference(),
                MoneyDto.from(p.amount()), p.getStatus().name(), p.getFailureReason(), p.getCreatedAt(), p.getPaidAt());
    }
}
