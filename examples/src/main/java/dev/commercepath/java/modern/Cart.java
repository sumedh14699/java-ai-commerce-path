package dev.commercepath.java.modern;

import java.util.List;
import java.util.Objects;

// region cart
/**
 * A cart as plain data. The compact constructors check every value once, so a Cart that
 * exists is always valid. Amounts are whole paise.
 */
public record Cart(String id, List<Line> lines) {

    public record Line(String sku, int quantity, long unitPricePaise) {
        public Line {
            Objects.requireNonNull(sku, "sku");
            if (quantity < 1) {
                throw new IllegalArgumentException("quantity must be at least 1 for " + sku);
            }
            if (unitPricePaise < 0) {
                throw new IllegalArgumentException("price must not be negative for " + sku);
            }
        }

        public long totalPaise() {
            return Math.multiplyExact(unitPricePaise, quantity);
        }
    }

    public Cart {
        Objects.requireNonNull(id, "id");
        lines = List.copyOf(lines);   // our own unmodifiable copy; also rejects null lines
    }

    public long totalPaise() {
        long total = 0;
        for (Line line : lines) {
            total = Math.addExact(total, line.totalPaise());
        }
        return total;
    }
}
// endregion cart
