package com.notclassic.studio.infrastructure;

import com.notclassic.studio.domain.GarmentView;
import com.notclassic.studio.domain.Gender;
import com.notclassic.studio.domain.MockupTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MockupTemplateRepository extends JpaRepository<MockupTemplate, Long> {

    List<MockupTemplate> findAllByGarmentTypeIdOrderByMannequinAscViewAsc(Long garmentTypeId);

    Optional<MockupTemplate> findByGarmentTypeIdAndMannequinAndView(Long garmentTypeId, Gender mannequin, GarmentView view);

    boolean existsByGarmentTypeIdAndMannequinAndView(Long garmentTypeId, Gender mannequin, GarmentView view);
}
