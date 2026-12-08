package com.notclassic.content.infrastructure;

import com.notclassic.content.domain.Testimonial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TestimonialRepository extends JpaRepository<Testimonial, Long> {

    List<Testimonial> findAllByApprovedTrueOrderByPositionAscIdAsc();
}
