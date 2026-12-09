package com.notclassic.events.infrastructure;

import com.notclassic.events.domain.Event;
import com.notclassic.events.domain.EventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findAllByStatusOrderByStartsAtAsc(EventStatus status);

    List<Event> findAllByOrderByStartsAtDesc();

    Optional<Event> findBySlugAndStatusIn(String slug, List<EventStatus> statuses);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);
}
