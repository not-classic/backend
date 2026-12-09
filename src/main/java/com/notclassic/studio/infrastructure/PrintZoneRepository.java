package com.notclassic.studio.infrastructure;

import com.notclassic.studio.domain.PrintZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PrintZoneRepository extends JpaRepository<PrintZone, Long> {

    List<PrintZone> findAllByGarmentTypeIdOrderByPositionAscIdAsc(Long garmentTypeId);

    List<PrintZone> findAllByGarmentTypeIdAndActiveTrueOrderByPositionAscIdAsc(Long garmentTypeId);

    boolean existsByGarmentTypeIdAndCode(Long garmentTypeId, String code);

    boolean existsByGarmentTypeIdAndCodeAndIdNot(Long garmentTypeId, String code, Long id);
}
