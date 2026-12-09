package com.notclassic.ordering.domain;

import com.notclassic.shared.domain.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private final Instant now = Instant.parse("2026-12-09T10:00:00Z");

    private Order order() {
        return Order.create(new Order.Draft(null, "a@b.bf", "+22670000000", "fr", Map.of("city", "Ouagadougou"), "BF", 1L,
                        null, Money.xof(1500), Money.xof(5000), now.plusSeconds(900)),
                List.of(OrderItem.product(1L, "Mindset Polo", "SKU", "M", "Blanc", 2, Money.xof(25000), null),
                        OrderItem.ticket(3L, null, "Night — Entry", null, null, null, 1, Money.xof(10000), null)),
                "a".repeat(64), now);
    }

    @Test
    void computesTotalsAndReadableNumber() {
        Order o = order();
        assertThat(o.subtotal()).isEqualTo(Money.xof(60000));
        assertThat(o.total()).isEqualTo(Money.xof(60000 + 1500 - 5000));
        assertThat(o.getNumber()).matches("^NC-20261209-[A-Z0-9]{4}$");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.EN_ATTENTE_PAIEMENT);
        assertThat(o.getItems().get(1).kind()).isEqualTo(OrderItem.Kind.TICKET);
        assertThat(o.getItems().get(1).getSizeLabel()).isEqualTo("-");
    }

    @Test
    void discountNeverExceedsSubtotal() {
        Order o = Order.create(new Order.Draft(null, "a@b.bf", "1", "fr", Map.of(), "BF", 1L, 9L, Money.xof(0),
                Money.xof(999_999), null), List.of(OrderItem.product(1L, "X", null, "M", "N", 1, Money.xof(10000), null)), "h", now);
        assertThat(o.discount()).isEqualTo(Money.xof(10000));
        assertThat(o.total()).isEqualTo(Money.xof(0));
    }

    @Test
    void paymentClosesTheReservation() {
        Order o = order();
        assertThat(o.isReservationExpired(now.plusSeconds(901))).isTrue();
        o.transitionTo(OrderStatus.PAYEE, now);
        assertThat(o.getPaidAt()).isEqualTo(now);
        assertThat(o.getReservationExpiresAt()).isNull();
        assertThat(o.isReservationExpired(now.plusSeconds(10_000))).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
            "EN_ATTENTE_PAIEMENT, PAYEE, true", "EN_ATTENTE_PAIEMENT, CONFIRMEE, true", "EN_ATTENTE_PAIEMENT, ANNULEE, true",
            "EN_ATTENTE_PAIEMENT, EXPEDIEE, false", "PAYEE, EN_PRODUCTION, true", "PAYEE, EXPEDIEE, true",
            "PAYEE, ANNULEE, false", "PAYEE, REMBOURSEE, true", "CONFIRMEE, ANNULEE, true", "EN_PRODUCTION, PRETE, true",
            "PRETE, EXPEDIEE, true", "EXPEDIEE, LIVREE, true", "EXPEDIEE, PAYEE, false", "LIVREE, REMBOURSEE, true",
            "ANNULEE, PAYEE, false", "REMBOURSEE, LIVREE, false"})
    void stateMachine(OrderStatus from, OrderStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    void invalidTransitionIsRejected() {
        Order o = order();
        o.transitionTo(OrderStatus.ANNULEE, now);
        assertThat(o.getCancelledAt()).isEqualTo(now);
        assertThat(o.getStatus().isFinal()).isTrue();
        assertThatThrownBy(() -> o.transitionTo(OrderStatus.PAYEE, now))
                .isInstanceOf(InvalidOrderTransitionException.class)
                .hasMessageContaining("ANNULEE").hasMessageContaining("PAYEE");
    }
}
