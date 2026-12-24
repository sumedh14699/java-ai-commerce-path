package dev.commercepath.java.streams;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

// region model
/** An order as the reports see it. Amounts are whole paise (₹1 = 100 paise). */
public record Order(String id, Status status, LocalDate placedOn, List<Line> lines) {

    public enum Status { PLACED, PAID, SHIPPED, CANCELLED }

    public record Line(String sku, int quantity, long unitPricePaise) {
        public Line {
            Objects.requireNonNull(sku, "sku");
            if (quantity < 1 || unitPricePaise < 0) {
                throw new IllegalArgumentException("bad line for " + sku);
            }
        }

        public long totalPaise() {
            return Math.multiplyExact(unitPricePaise, quantity);
        }
    }

    /** One status change, as it arrives from the order service. */
    public record Change(String orderId, Status status, Instant at) {}

    public Order {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(placedOn, "placedOn");
        lines = List.copyOf(lines);
    }

    public long totalPaise() {
        return lines.stream().mapToLong(Line::totalPaise).reduce(0L, Math::addExact);
    }

    /** Paid and shipped orders count as sales; placed and cancelled ones do not. */
    public boolean isSale() {
        return status == Status.PAID || status == Status.SHIPPED;
    }
}
// endregion model
