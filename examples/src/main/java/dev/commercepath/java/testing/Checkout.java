package dev.commercepath.java.testing;

import java.util.ArrayList;
import java.util.List;

/** Places an order: reserve stock for every line, price each line, then save the order. */
public final class Checkout {

    // region ports
    /** The price service. Prices always come from here, never from the client. */
    public interface Prices {
        long pricePaise(String sku);
    }

    public interface Stock {
        boolean reserve(String sku, int quantity);

        void release(String sku, int quantity);
    }

    public interface Orders {
        /** Saves the order and returns its ID. Saving the same idempotency key twice returns the first ID. */
        String save(Order order);
    }
    // endregion ports

    public record Line(String sku, int quantity) {
        public Line {
            if (quantity < 1) {
                throw new IllegalArgumentException("quantity must be at least 1");
            }
        }
    }

    public record Order(String idempotencyKey, String customerId, List<Line> lines, long totalPaise) {
        public Order {
            lines = List.copyOf(lines);
        }
    }

    public sealed interface Result permits Placed, OutOfStock {}

    public record Placed(String orderId, long totalPaise) implements Result {}

    public record OutOfStock(String sku) implements Result {}

    private final Prices prices;
    private final Stock stock;
    private final Orders orders;

    public Checkout(Prices prices, Stock stock, Orders orders) {
        this.prices = prices;
        this.stock = stock;
        this.orders = orders;
    }

    // region place
    public Result place(String idempotencyKey, String customerId, List<Line> lines) {
        List<Line> reserved = new ArrayList<>();
        try {
            for (Line line : lines) {
                if (!stock.reserve(line.sku(), line.quantity())) {
                    releaseAll(reserved);
                    return new OutOfStock(line.sku());
                }
                reserved.add(line);
            }
            long total = 0;
            for (Line line : lines) {
                total = Math.addExact(total, Math.multiplyExact(prices.pricePaise(line.sku()), line.quantity()));
            }
            String orderId = orders.save(new Order(idempotencyKey, customerId, lines, total));
            return new Placed(orderId, total);
        } catch (RuntimeException e) {
            releaseAll(reserved);   // a failed checkout must not keep stock away from other shoppers
            throw e;
        }
    }
    // endregion place

    /** Takes each line off the list before releasing it, so each line is released at most once, even if one fails. */
    private void releaseAll(List<Line> reserved) {
        while (!reserved.isEmpty()) {
            Line line = reserved.remove(0);
            stock.release(line.sku(), line.quantity());
        }
    }
}
