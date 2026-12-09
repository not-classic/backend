package com.notclassic.events.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketTierTest {

    private final Instant now = Instant.parse("2026-12-09T12:00:00Z");

    private TicketTier tier(EventStatus status, Instant startsAt, int quantity) {
        Event e = new Event();
        e.setStatus(status);
        e.setStartsAt(startsAt);
        TicketTier t = new TicketTier();
        t.changeQuantity(quantity);
        return e.addTier(t);
    }

    @Test
    void onSaleOnlyWhenPublishedUpcomingWithinWindowAndNotSoldOut() {
        Instant future = now.plus(10, ChronoUnit.DAYS);
        assertThat(tier(EventStatus.PUBLISHED, future, 10).isOnSale(now)).isTrue();
        assertThat(tier(EventStatus.DRAFT, future, 10).isOnSale(now)).isFalse();
        assertThat(tier(EventStatus.PUBLISHED, now.minusSeconds(60), 10).isOnSale(now)).isFalse();

        TicketTier later = tier(EventStatus.PUBLISHED, future, 10);
        later.setSalesStart(now.plus(1, ChronoUnit.DAYS));
        assertThat(later.isOnSale(now)).isFalse();
        TicketTier closed = tier(EventStatus.PUBLISHED, future, 10);
        closed.setSalesEnd(now);
        assertThat(closed.isOnSale(now)).isFalse();
        TicketTier inactive = tier(EventStatus.PUBLISHED, future, 10);
        inactive.setActive(false);
        assertThat(inactive.isOnSale(now)).isFalse();
    }

    @Test
    void reserveConfirmReleaseKeepCountsConsistent() {
        TicketTier t = tier(EventStatus.PUBLISHED, now.plus(1, ChronoUnit.DAYS), 5);
        t.setMaxPerOrder(4);
        t.reserve(3);
        assertThat(t.remaining()).isEqualTo(2);
        assertThatThrownBy(() -> t.reserve(3)).isInstanceOf(IllegalStateException.class);
        t.confirm(2);
        t.release(1);
        assertThat(t.getSoldQuantity()).isEqualTo(2);
        assertThat(t.getReservedQuantity()).isZero();
        assertThat(t.remaining()).isEqualTo(3);
        assertThatThrownBy(() -> t.confirm(1)).isInstanceOf(IllegalStateException.class);
        t.reserve(3);
        assertThat(t.isSoldOut()).isTrue();
        assertThat(t.isOnSale(now)).isFalse();
    }

    @Test
    void quantityNeverBelowSoldOrReserved() {
        TicketTier t = tier(EventStatus.PUBLISHED, now.plus(1, ChronoUnit.DAYS), 10);
        t.reserve(4);
        t.confirm(2);
        assertThatThrownBy(() -> t.changeQuantity(3)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> t.changeQuantity(0)).isInstanceOf(IllegalArgumentException.class);
        t.changeQuantity(4);
        assertThat(t.remaining()).isZero();
    }

    @Test
    void eventAggregatesAndPastFlag() {
        Event e = new Event();
        e.setStatus(EventStatus.PUBLISHED);
        e.setStartsAt(now.minus(2, ChronoUnit.HOURS));
        assertThat(e.isPast(now)).isTrue();
        e.setEndsAt(now.plus(2, ChronoUnit.HOURS));
        assertThat(e.isPast(now)).isFalse();
        TicketTier a = new TicketTier();
        a.changeQuantity(10);
        e.addTier(a);
        TicketTier b = new TicketTier();
        b.changeQuantity(5);
        b.setActive(false);
        e.addTier(b);
        assertThat(e.capacity()).isEqualTo(10);
    }
}
