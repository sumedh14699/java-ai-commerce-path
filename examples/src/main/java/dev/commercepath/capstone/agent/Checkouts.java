package dev.commercepath.capstone.agent;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the customer approves: their cart, frozen at the shop's prices under an id. Confirming orders exactly those
 * lines, once. In the capstone, preparing also holds the stock and confirming takes the simulated payment, as in
 * the cart and orders lessons; both are left out here.
 */
public final class Checkouts {

    // region records
    public record Line(String sku, String name, String size, int quantity,
            long priceRupees) {
    }

    public record Checkout(String id, String customerId, List<Line> lines,
            long totalRupees, Instant expiresAt) {

        /** What the customer's app shows: from the checkout, not the model. */
        public String describe() {
            StringBuilder text = new StringBuilder();
            for (Line l : lines) {
                text.append(l.quantity()).append(" x ").append(l.name())
                        .append(", UK ").append(l.size()).append(", ")
                        .append(Shop.rupees(l.priceRupees() * l.quantity()))
                        .append(". ");
            }
            return text.append("Total ").append(Shop.rupees(totalRupees))
                    .toString();
        }
    }

    public record Order(String id, String checkoutId, String customerId,
            List<Line> lines, long totalRupees) {
    }
    // endregion records

    private final Shop shop;
    private final Duration holdFor;
    private final Map<String, Checkout> checkouts = new HashMap<>();
    private final Map<String, Order> orders = new LinkedHashMap<>(); // by checkout id
    private final Set<String> declined = new HashSet<>();

    public Checkouts(Shop shop, Duration holdFor) {
        this.shop = shop;
        this.holdFor = holdFor;
    }

    // region prepare
    /** Freezes the customer's cart as it is now, at today's prices. */
    public synchronized Checkout prepare(String customerId, Instant now) {
        Shop.Cart cart = shop.cart(customerId);
        if (cart.lines().isEmpty()) {
            throw new ShopException("The cart is empty");
        }
        List<Line> lines = cart.lines().stream()
                .map(l -> new Line(l.sku(), l.name(), l.size(), l.quantity(),
                        l.priceRupees()))
                .toList();
        String id = "C-" + (101 + checkouts.size());
        Checkout checkout = new Checkout(id, customerId, lines, cart.totalRupees(),
                now.plus(holdFor));
        checkouts.put(id, checkout);
        return checkout;
    }
    // endregion prepare

    // region confirm
    /** The customer's yes. Confirming again returns the same order. */
    public synchronized Order confirm(String checkoutId, String customerId,
            Instant now) {
        find(checkoutId, customerId);
        Order done = orders.get(checkoutId);
        if (done != null) {
            return done; // a retry, or a second click: no second order
        }
        Checkout checkout = checkouts.get(checkoutId);
        if (declined.contains(checkoutId)) {
            throw new ShopException("Checkout " + checkoutId
                    + " was declined. Nothing was ordered");
        }
        if (!now.isBefore(checkout.expiresAt())) {
            throw new ShopException(
                    "Checkout " + checkoutId + " has expired. Nothing was ordered");
        }
        String orderId = "O-" + (1001 + orders.size());
        Order order = new Order(orderId, checkoutId, customerId, checkout.lines(),
                checkout.totalRupees());
        orders.put(checkoutId, order);
        return order;
    }

    /** The customer's no. A declined checkout can never be confirmed. */
    public synchronized void decline(String checkoutId, String customerId) {
        find(checkoutId, customerId);
        if (orders.containsKey(checkoutId)) {
            throw new ShopException("Checkout " + checkoutId
                    + " is already ordered; cancel the order instead");
        }
        declined.add(checkoutId);
    }

    /** Another customer's checkout looks the same as one that does not exist. */
    private void find(String checkoutId, String customerId) {
        Checkout checkout = checkouts.get(checkoutId);
        if (checkout == null || !checkout.customerId().equals(customerId)) {
            throw new ShopException(
                    "There is no checkout " + checkoutId + " for this customer");
        }
    }
    // endregion confirm

    public synchronized List<Order> orders() {
        return List.copyOf(orders.values());
    }
}
