package dev.commercepath.spring.core;

import java.util.Map;

/** Prices a cart. It depends on two small interfaces and knows nothing about Spring. */
public final class CartPricer {

    /** Where prices come from: a database in production, a map in a test. */
    public interface PriceList {
        long pricePaise(String sku);
    }

    /** A rule that takes something off the subtotal. */
    public interface Discounts {
        long discountPaise(long subtotalPaise);
    }

    // region constructor
    private final PriceList prices;
    private final Discounts discounts;

    /** Constructor injection: the fields are final, and a CartPricer cannot exist without both. */
    public CartPricer(PriceList prices, Discounts discounts) {
        this.prices = prices;
        this.discounts = discounts;
    }
    // endregion constructor

    public long totalPaise(Map<String, Integer> quantities) {
        long subtotal = 0;
        for (Map.Entry<String, Integer> line : quantities.entrySet()) {
            subtotal = Math.addExact(subtotal, Math.multiplyExact(prices.pricePaise(line.getKey()), line.getValue()));
        }
        return subtotal - Math.min(subtotal, discounts.discountPaise(subtotal));
    }
}
