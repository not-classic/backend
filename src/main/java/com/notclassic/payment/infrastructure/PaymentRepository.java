package com.notclassic.payment.infrastructure;

import com.notclassic.payment.domain.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Idempotence des webhooks (clé = provider_reference) : la ligne est verrouillée pendant son traitement. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.provider = :provider and p.providerReference = :reference")
    Optional<Payment> findForUpdate(String provider, String reference);

    List<Payment> findAllByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<Payment> findByProviderAndProviderReference(String provider, String providerReference);

    Optional<Payment> findFirstByOrderIdOrderByCreatedAtDesc(Long orderId);

    Page<Payment> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
