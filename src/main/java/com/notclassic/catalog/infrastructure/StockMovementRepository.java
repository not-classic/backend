package com.notclassic.catalog.infrastructure;

import com.notclassic.catalog.domain.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    List<StockMovement> findAllByVariantIdOrderByCreatedAtDesc(Long variantId);
}
