package dev.commercepath.spring.security;

/** An order as this API returns it. */
public record PlacedOrder(String id, String customerId, long totalPaise, String status) {

    PlacedOrder refunded() {
        return new PlacedOrder(id, customerId, totalPaise, "REFUNDED");
    }
}
