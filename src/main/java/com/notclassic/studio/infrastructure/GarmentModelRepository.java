package com.notclassic.studio.infrastructure;

import com.notclassic.studio.domain.GarmentModel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GarmentModelRepository extends JpaRepository<GarmentModel, Long> {

    Optional<GarmentModel> findByGarmentTypeId(Long garmentTypeId);
}
