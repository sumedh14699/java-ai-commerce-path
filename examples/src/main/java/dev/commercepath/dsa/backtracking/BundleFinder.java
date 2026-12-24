package dev.commercepath.dsa.backtracking;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Bundles for a product configurator: one product from each slot (say a phone, a case and a
 * charger) with a total within the shopper's budget. The number of combinations multiplies with
 * every slot, so the search prunes any branch that cannot stay within budget.
 */
public final class BundleFinder {

    private BundleFinder() {
    }

    // region model
    public record Product(String sku, long pricePaise) {
        public Product {
            Objects.requireNonNull(sku, "sku");
            if (pricePaise < 0) {
                throw new IllegalArgumentException("price must not be negative: " + sku);
            }
        }
    }

    public record Bundle(List<Product> items, long totalPaise) {
    }

    /** The bundles found, and how many partial bundles the search tried: a measure of the work. */
    public record Result(List<Bundle> bundles, long branchesTried) {
    }
    // endregion model

    // region search
    public static Result within(List<List<Product>> slots, long budgetPaise, int limit) {
        if (slots.isEmpty() || budgetPaise < 0 || limit < 0) {
            throw new IllegalArgumentException("Need at least one slot, a budget of 0 or more and a limit of 0 or more");
        }
        if (slots.stream().anyMatch(List::isEmpty)) {
            return new Result(List.of(), 0);            // a slot with no options: no bundle is possible
        }
        List<List<Product>> sorted = new ArrayList<>();
        for (List<Product> slot : slots) {
            List<Product> copy = new ArrayList<>(slot);
            copy.sort(Comparator.comparingLong(Product::pricePaise).thenComparing(Product::sku));
            sorted.add(copy);
        }
        // cheapestRest[i]: the least the slots from i to the end can cost together.
        long[] cheapestRest = new long[sorted.size() + 1];
        for (int i = sorted.size() - 1; i >= 0; i--) {
            cheapestRest[i] = cheapestRest[i + 1] + sorted.get(i).get(0).pricePaise();
        }
        Search search = new Search(sorted, cheapestRest, budgetPaise, limit);
        search.explore(0, 0, new ArrayList<>());
        return new Result(search.found, search.tried);
    }

    private static final class Search {
        final List<List<Product>> slots;
        final long[] cheapestRest;
        final long budget;
        final int limit;
        final List<Bundle> found = new ArrayList<>();
        long tried;

        Search(List<List<Product>> slots, long[] cheapestRest, long budget, int limit) {
            this.slots = slots;
            this.cheapestRest = cheapestRest;
            this.budget = budget;
            this.limit = limit;
        }

        /** Returns false once the limit is reached, so every level stops at once. */
        boolean explore(int slot, long total, List<Product> path) {
            if (found.size() >= limit) {
                return false;
            }
            if (slot == slots.size()) {
                found.add(new Bundle(List.copyOf(path), total));
                return found.size() < limit;
            }
            for (Product p : slots.get(slot)) {
                // Even the cheapest choices for the remaining slots would break the budget. Options
                // are sorted by price, so every later option here would too: stop this slot.
                if (total + p.pricePaise() + cheapestRest[slot + 1] > budget) {
                    break;
                }
                tried++;
                path.add(p);                            // choose
                boolean more = explore(slot + 1, total + p.pricePaise(), path);
                path.remove(path.size() - 1);           // undo
                if (!more) {
                    return false;
                }
            }
            return true;
        }
    }
    // endregion search
}
