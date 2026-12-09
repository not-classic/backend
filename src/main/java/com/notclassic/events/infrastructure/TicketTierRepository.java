package com.notclassic.events.infrastructure;

import com.notclassic.events.domain.TicketTier;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface TicketTierRepository extends JpaRepository<TicketTier, Long> {

    /** Verrou ligne : ventes concurrentes de la même catégorie sérialisées. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TicketTier t join fetch t.event where t.id = :id")
    Optional<TicketTier> findForUpdate(Long id);
}
