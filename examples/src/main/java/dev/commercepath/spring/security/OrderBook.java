package dev.commercepath.spring.security;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Orders kept in memory, so the security lesson needs no database. */
public final class OrderBook {

    private final Map<String, PlacedOrder> orders = new ConcurrentHashMap<>();

    public OrderBook(PlacedOrder... initial) {
        for (PlacedOrder order : initial) {
            orders.put(order.id(), order);
        }
    }

    public Optional<PlacedOrder> find(String id) {
        return Optional.ofNullable(orders.get(id));
    }

    public Optional<PlacedOrder> refund(String id) {
        return Optional.ofNullable(orders.computeIfPresent(id, (key, order) -> order.refunded()));
    }
}
