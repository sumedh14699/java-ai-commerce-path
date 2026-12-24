package dev.commercepath.dsa.dp;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pick wishlist items to buy with a gift card: the most total priority without going over the
 * card's balance. It is a 0/1 knapsack, with whole rupees as the capacity.
 */
public final class BudgetPicker {

    /** Items times budget: past this, the table would take more memory than a request should. */
    public static final long MAX_CELLS = 10_000_000;

    private BudgetPicker() {
    }

    // region model
    /** priceRupees is rounded up from the real price, so a pick never goes over the balance. */
    public record Item(String sku, int priceRupees, int priority) {
        public Item {
            Objects.requireNonNull(sku, "sku");
            if (priceRupees < 0 || priority < 0) {
                throw new IllegalArgumentException("price and priority must not be negative: " + sku);
            }
        }
    }

    public record Pick(List<Item> items, int spentRupees, int priority) {
    }
    // endregion model

    // region pick
    public static Pick best(List<Item> wishlist, int budgetRupees) {
        if (budgetRupees < 0) {
            throw new IllegalArgumentException("budget must not be negative");
        }
        int n = wishlist.size();
        if (Math.max(1L, n) * (budgetRupees + 1L) > MAX_CELLS) {   // long maths: budget + 1 can overflow an int
            throw new IllegalArgumentException("Too many items for this budget: " + n + " x " + budgetRupees);
        }
        int[] best = new int[budgetRupees + 1];        // one row of values, as in knapsackOneRow
        boolean[][] took = new boolean[n][];            // took[i][b]: item i is in the best pick for budget b
        for (int i = 0; i < n; i++) {
            Item item = wishlist.get(i);
            took[i] = new boolean[budgetRupees + 1];
            for (int b = budgetRupees; b >= item.priceRupees(); b--) {
                int with = best[b - item.priceRupees()] + item.priority();
                if (with > best[b]) {                   // strictly better: ties keep the earlier items
                    best[b] = with;
                    took[i][b] = true;
                }
            }
        }
        List<Item> chosen = new ArrayList<>();
        int b = budgetRupees;
        for (int i = n - 1; i >= 0; i--) {              // walk back: was item i in the best pick for b?
            if (took[i][b]) {
                chosen.add(wishlist.get(i));
                b -= wishlist.get(i).priceRupees();
            }
        }
        List<Item> items = chosen.reversed();
        int spent = items.stream().mapToInt(Item::priceRupees).sum();
        return new Pick(List.copyOf(items), spent, best[budgetRupees]);
    }
    // endregion pick
}
