package com.notclassic.shipping.infrastructure;

import com.notclassic.shipping.domain.ShippingZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShippingZoneRepository extends JpaRepository<ShippingZone, Long> {

    List<ShippingZone> findAllByOrderByPositionAscIdAsc();

    List<ShippingZone> findAllByActiveTrueOrderByPositionAscIdAsc();

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);
}
