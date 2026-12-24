package dev.commercepath.dsa.greedy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Greedy algorithms make the choice that looks best now and never go back on it. That is only
 * safe when there is a reason, so each method here says why it works, and the tests check each
 * one against a slower method that tries every possibility.
 */
public final class Greedy {

    /** Trying every subset of more bookings than this takes too long. */
    public static final int MAX_BRUTE_FORCE = 20;

    private Greedy() {
    }

    // region model
    /** A booking of one room or one delivery slot. It includes start and ends just before end. */
    public record Booking(int start, int end) {
        public Booking {
            if (end <= start) {
                throw new IllegalArgumentException("A booking must end after it starts: " + start + "-" + end);
            }
        }

        boolean overlaps(Booking other) {
            return start < other.end && other.start < end;
        }
    }
    // endregion model

    // region brute-force
    /** The most bookings that do not overlap, by trying every subset: O(2^n · n²). */
    public static int mostBookingsByEverySubset(List<Booking> bookings) {
        int n = bookings.size();
        if (n > MAX_BRUTE_FORCE) {
            throw new IllegalArgumentException("Too many bookings to try every subset: " + n);
        }
        int best = 0;
        for (int mask = 0; mask < 1 << n; mask++) {
            if (Integer.bitCount(mask) > best && noneOverlap(bookings, mask)) {
                best = Integer.bitCount(mask);
            }
        }
        return best;
    }

    private static boolean noneOverlap(List<Booking> bookings, int mask) {
        for (int i = 0; i < bookings.size(); i++) {
            for (int j = i + 1; j < bookings.size(); j++) {
                boolean both = (mask >> i & 1) == 1 && (mask >> j & 1) == 1;
                if (both && bookings.get(i).overlaps(bookings.get(j))) {
                    return false;
                }
            }
        }
        return true;
    }
    // endregion brute-force

    // region earliest-end
    /** O(n log n): sort by end, then keep every booking that starts once the last kept one has ended. */
    public static List<Booking> mostBookings(List<Booking> bookings) {
        List<Booking> byEnd = new ArrayList<>(bookings);
        byEnd.sort(Comparator.comparingInt(Booking::end).thenComparingInt(Booking::start));
        List<Booking> kept = new ArrayList<>();
        int freeFrom = Integer.MIN_VALUE;
        for (Booking b : byEnd) {
            if (b.start() >= freeFrom) {                // starting exactly when the last one ends is fine
                kept.add(b);
                freeFrom = b.end();
            }
        }
        return kept;
    }
    // endregion earliest-end

    // region reach
    /** From square i you may move forward up to steps[i] squares. Can you reach the last square? O(n). */
    public static boolean canReachEnd(int[] steps) {
        if (steps.length == 0) {
            throw new IllegalArgumentException("Need at least one square");
        }
        long farthest = 0;                              // long: i + steps[i] can pass Integer.MAX_VALUE
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] < 0) {
                throw new IllegalArgumentException("Steps must not be negative: " + steps[i]);
            }
            if (i > farthest) {
                return false;                           // a gap: no square before i reaches it
            }
            farthest = Math.max(farthest, (long) i + steps[i]);
        }
        return true;
    }
    // endregion reach

    // region gas
    /**
     * Stations on a loop: fuel[i] can be filled at station i, and driving on to the next costs
     * cost[i]. The first station you can start from and drive all the way round, or -1. O(n).
     */
    public static int startingStation(int[] fuel, int[] cost) {
        if (fuel.length != cost.length) {
            throw new IllegalArgumentException("Need one fuel and one cost per station");
        }
        long total = 0;
        long tank = 0;
        int start = 0;
        for (int i = 0; i < fuel.length; i++) {
            long gain = (long) fuel[i] - cost[i];
            total += gain;
            tank += gain;
            if (tank < 0) {                             // ran dry after i: no station from start to i works
                start = i + 1;
                tank = 0;
            }
        }
        return fuel.length > 0 && total >= 0 ? start : -1;
    }
    // endregion gas

    // region candy
    /**
     * Delivery partners wait in a queue, each with a rating. Everyone gets at least one bonus
     * coupon, and anyone rated higher than a neighbour gets more coupons than that neighbour.
     * The fewest coupons in total, in two passes: O(n).
     */
    public static long fewestCoupons(int[] ratings) {
        int n = ratings.length;
        int[] give = new int[n];
        Arrays.fill(give, 1);
        for (int i = 1; i < n; i++) {                   // left to right: beat the left neighbour
            if (ratings[i] > ratings[i - 1]) {
                give[i] = give[i - 1] + 1;
            }
        }
        for (int i = n - 2; i >= 0; i--) {              // right to left: beat the right one too
            if (ratings[i] > ratings[i + 1]) {
                give[i] = Math.max(give[i], give[i + 1] + 1);
            }
        }
        return Arrays.stream(give).asLongStream().sum();
    }
    // endregion candy
}
