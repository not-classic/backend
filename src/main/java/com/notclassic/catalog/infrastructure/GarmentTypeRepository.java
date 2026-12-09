package com.notclassic.catalog.infrastructure;

import com.notclassic.catalog.domain.GarmentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GarmentTypeRepository extends JpaRepository<GarmentType, Long> {

    List<GarmentType> findAllByOrderByPositionAscIdAsc();

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);
}
