package com.notclassic.shipping.infrastructure;

import com.notclassic.shipping.domain.ShippingMethod;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShippingMethodRepository extends JpaRepository<ShippingMethod, Long> {
}
