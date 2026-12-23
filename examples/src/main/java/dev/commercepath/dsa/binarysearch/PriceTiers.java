package dev.commercepath.dsa.binarysearch;

import java.util.List;

/**
 * Quantity-based price tiers, such as "1 to 9 at ₹250, 10 to 49 at ₹220, 50 or more at
 * ₹200". The tiers are sorted by minimum quantity, so finding the tier for a quantity is
 * a binary search for the last tier whose minimum is at most that quantity.
 */
public final class PriceTiers {

    public record Tier(int minQuantity, long unitPricePaise) {
        public Tier {
            if (minQuantity < 1) {
                throw new IllegalArgumentException("minQuantity must be at least 1: " + minQuantity);
            }
            if (unitPricePaise < 0) {
                throw new IllegalArgumentException("unitPricePaise must not be negative: " + unitPricePaise);
            }
        }
    }

    private final int[] minimums;
    private final long[] prices;

    // region tiers
    public PriceTiers(List<Tier> tiers) {
        if (tiers.isEmpty() || tiers.getFirst().minQuantity() != 1) {
            throw new IllegalArgumentException("The first tier must start at quantity 1");
        }
        minimums = new int[tiers.size()];
        prices = new long[tiers.size()];
        for (int i = 0; i < tiers.size(); i++) {
            Tier tier = tiers.get(i);
            if (i > 0 && tier.minQuantity() <= minimums[i - 1]) {
                throw new IllegalArgumentException("Tiers must have strictly increasing minimums: " + tiers);
            }
            minimums[i] = tier.minQuantity();
            prices[i] = tier.unitPricePaise();
        }
    }

    /** O(log t) for t tiers: the unit price that applies to this quantity. */
    public long unitPriceFor(int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1: " + quantity);
        }
        // The last tier with minimum <= quantity is one before the first tier with minimum > quantity.
        int lo = 0;
        int hi = minimums.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (minimums[mid] > quantity) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return prices[lo - 1];   // lo >= 1 because minimums[0] == 1 <= quantity
    }
    // endregion tiers

    public long lineTotalPaise(int quantity) {
        return Math.multiplyExact(unitPriceFor(quantity), quantity);
    }
}
