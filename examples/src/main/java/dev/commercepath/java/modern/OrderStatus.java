package dev.commercepath.java.modern;

import java.time.LocalDate;

// region status
public enum OrderStatus {
    PLACED, PAID, PACKED, SHIPPED, DELIVERED, CANCELLED;

    /** A switch expression must cover every constant. Several labels can share one arm. */
    public boolean canCancel() {
        return switch (this) {
            case PLACED, PAID, PACKED -> true;
            case SHIPPED, DELIVERED, CANCELLED -> false;
        };
    }

    /** An arm that needs more than one expression is a block, and {@code yield} gives its value. */
    public String customerMessage(LocalDate arrives) {
        return switch (this) {
            case PLACED, PAID -> "We have your order.";
            case PACKED -> "Packed, waiting for the courier.";
            case SHIPPED -> {
                String when = arrives == null ? "soon" : "on " + arrives;
                yield "On its way, arriving " + when + ".";
            }
            case DELIVERED -> "Delivered.";
            case CANCELLED -> "Cancelled. Any payment will be refunded.";
        };
    }
}
// endregion status
