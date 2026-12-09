package com.notclassic.ordering.domain;

/** Transition interdite par la machine à états (HTTP 409). */
public class InvalidOrderTransitionException extends RuntimeException {

    private final OrderStatus from;
    private final OrderStatus to;

    public InvalidOrderTransitionException(OrderStatus from, OrderStatus to) {
        super("Order cannot go from " + from + " to " + to);
        this.from = from;
        this.to = to;
    }

    public OrderStatus from() {
        return from;
    }

    public OrderStatus to() {
        return to;
    }
}
