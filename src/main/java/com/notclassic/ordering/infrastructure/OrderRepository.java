package com.notclassic.ordering.infrastructure;

import com.notclassic.ordering.domain.Order;
import com.notclassic.ordering.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByNumber(String number);

    boolean existsByNumber(String number);

    /** Verrou ligne : le webhook de paiement, l'expiration et l'admin ne modifient jamais la commande en parallèle. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findForUpdate(Long id);

    @Query("select o.id from Order o where o.status = :status and o.reservationExpiresAt <= :now")
    List<Long> findExpiredReservations(OrderStatus status, Instant now);

    List<Order> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("""
            select o.id from Order o
            where o.kind = com.notclassic.ordering.domain.OrderKind.TICKETS
              and o.status = com.notclassic.ordering.domain.OrderStatus.CONFIRMEE
              and o.paidAt is null and o.createdAt <= :createdBefore
            """)
    List<Long> findUnpaidTicketReservations(Instant createdBefore);

    @Query("""
            select o from Order o
            where (:status is null or o.status = :status)
              and (:q is null or lower(o.number) like lower(concat('%', cast(:q as string), '%'))
                   or lower(o.email) like lower(concat('%', cast(:q as string), '%'))
                   or o.phone like concat('%', cast(:q as string), '%'))
            order by o.createdAt desc
            """)
    Page<Order> search(OrderStatus status, String q, Pageable pageable);
}
