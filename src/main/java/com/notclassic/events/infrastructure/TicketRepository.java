package com.notclassic.events.infrastructure;

import com.notclassic.events.domain.Ticket;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    @EntityGraph(attributePaths = {"event", "tier"})
    Optional<Ticket> findByCode(String code);

    /** Verrou ligne : deux contrôleurs qui scannent le même billet en même temps ne le valident qu'une fois. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t join fetch t.event join fetch t.tier where t.code = :code")
    Optional<Ticket> findByCodeForUpdate(String code);

    @EntityGraph(attributePaths = {"event", "tier"})
    List<Ticket> findAllByOrderIdOrderByIdAsc(Long orderId);

    @EntityGraph(attributePaths = {"event", "tier"})
    List<Ticket> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"event", "tier"})
    List<Ticket> findAllByEventIdOrderByCreatedAtDesc(Long eventId);

    boolean existsByCode(String code);

    boolean existsByOrderItemId(Long orderItemId);
}
