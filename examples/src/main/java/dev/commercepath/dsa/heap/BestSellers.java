package dev.commercepath.dsa.heap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * The best-selling SKUs by units sold. Counting takes one pass with a HashMap. Choosing the top
 * k of m SKUs with a heap of size k is O(m log k), where sorting every SKU would be O(m log m).
 */
public final class BestSellers {

    private BestSellers() {
    }

    // region model
    public record OrderLine(String sku, int quantity) {
        public OrderLine {
            Objects.requireNonNull(sku, "sku");
            if (quantity <= 0) {
                throw new IllegalArgumentException("quantity must be positive: " + sku);
            }
        }
    }

    public record Seller(String sku, long units) {
    }

    /** Most units first. Equal units go in SKU order, so the answer never depends on map order. */
    public static final Comparator<Seller> RANKING =
        Comparator.comparingLong(Seller::units).reversed().thenComparing(Seller::sku);
    // endregion model

    // region top
    public static List<Seller> top(Iterable<OrderLine> lines, int k) {
        if (k < 0) {
            throw new IllegalArgumentException("k must not be negative, got " + k);
        }
        Map<String, Long> units = new HashMap<>();
        for (OrderLine line : lines) {
            units.merge(line.sku(), (long) line.quantity(), Math::addExact);
        }

        // The reverse of the ranking: the head is the weakest seller kept, the next to go.
        // PriorityQueue breaks ties arbitrarily, so the SKU tie-break must be in the comparator.
        PriorityQueue<Seller> kept = new PriorityQueue<>(RANKING.reversed());
        for (Map.Entry<String, Long> e : units.entrySet()) {
            Seller candidate = new Seller(e.getKey(), e.getValue());
            if (kept.size() < k) {
                kept.add(candidate);
            } else if (k > 0 && RANKING.compare(candidate, kept.peek()) < 0) {   // ranks above the weakest
                kept.poll();
                kept.add(candidate);
            }
        }
        List<Seller> result = new ArrayList<>(kept);
        result.sort(RANKING);                       // the heap holds the right k, in heap order
        return result;
    }
    // endregion top
}
