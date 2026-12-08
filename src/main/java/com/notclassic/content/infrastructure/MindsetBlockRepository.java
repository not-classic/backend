package com.notclassic.content.infrastructure;

import com.notclassic.content.domain.MindsetBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MindsetBlockRepository extends JpaRepository<MindsetBlock, Long> {

    List<MindsetBlock> findAllByActiveTrueOrderByPositionAscIdAsc();
}
