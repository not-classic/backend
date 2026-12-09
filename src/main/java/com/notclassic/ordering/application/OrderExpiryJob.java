package com.notclassic.ordering.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** RG-05 : libère chaque minute le stock et les places des commandes non payées dont la réservation a expiré. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpiryJob {

    private final OrderService orders;

    @Scheduled(fixedDelayString = "${notclassic.orders.expiry-check-interval:PT1M}", initialDelayString = "PT30S")
    public void releaseExpiredReservations() {
        for (Long id : orders.unpaidTicketReservations()) {
            try {
                orders.expireTicketReservation(id);
            } catch (RuntimeException e) {
                log.warn("Could not expire ticket reservation {}: {}", id, e.getMessage());
            }
        }
        for (Long id : orders.expiredReservations()) {
            try {
                orders.expire(id); // une transaction par commande : un échec n'empêche pas les autres
            } catch (RuntimeException e) {
                log.warn("Could not expire order {}: {}", id, e.getMessage());
            }
        }
    }
}
