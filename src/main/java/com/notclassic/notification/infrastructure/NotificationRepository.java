package com.notclassic.notification.infrastructure;

import com.notclassic.notification.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByOrderIdAndType(Long orderId, Notification.Type type);

    List<Notification> findTop50ByStatusAndAttemptsLessThanOrderByCreatedAtAsc(Notification.Status status, int attempts);

    List<Notification> findAllByOrderIdOrderByCreatedAtAsc(Long orderId);
}
