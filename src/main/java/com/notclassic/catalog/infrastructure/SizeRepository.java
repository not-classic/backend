package com.notclassic.catalog.infrastructure;

import com.notclassic.catalog.domain.Size;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SizeRepository extends JpaRepository<Size, Long> {

    List<Size> findAllByOrderBySortOrderAscIdAsc();
}
