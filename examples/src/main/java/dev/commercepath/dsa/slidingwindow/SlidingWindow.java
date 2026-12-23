package dev.commercepath.dsa.slidingwindow;

import java.util.HashMap;
import java.util.Map;

/**
 * Sliding window templates. A window is a contiguous range {@code [left, right]}.
 * Instead of recomputing each range from scratch, keep a running answer and
 * update it as one element enters on the right and others leave on the left.
 */
public final class SlidingWindow {

    private SlidingWindow() {
    }

    // region brute-force
    /** O(n * k): adds up every window from scratch. Correct, but slow for large k. */
    public static long maxSumOfKBruteForce(int[] values, int k) {
        requireWindowSize(values, k);
        long best = Long.MIN_VALUE;
        for (int start = 0; start + k <= values.length; start++) {
            long sum = 0;
            for (int i = start; i < start + k; i++) {
                sum += values[i];
            }
            best = Math.max(best, sum);
        }
        return best;
    }
    // endregion brute-force

    // region fixed
    /** O(n): the best sum of k consecutive values. Each value is added once and removed once. */
    public static long maxSumOfK(int[] values, int k) {
        requireWindowSize(values, k);
        long sum = 0;
        for (int i = 0; i < k; i++) {
            sum += values[i];
        }
        long best = sum;
        for (int right = k; right < values.length; right++) {
            sum += values[right];      // value entering the window
            sum -= values[right - k];  // value leaving the window
            best = Math.max(best, sum);
        }
        return best;
    }
    // endregion fixed

    // region variable
    /** O(n): length of the longest run with no repeated character (counted in code points). */
    public static int longestUniqueRun(String text) {
        int[] chars = text.codePoints().toArray();
        Map<Integer, Integer> lastSeen = new HashMap<>();
        int left = 0;
        int best = 0;
        for (int right = 0; right < chars.length; right++) {
            Integer seen = lastSeen.get(chars[right]);
            if (seen != null && seen >= left) {
                left = seen + 1;  // jump past the earlier copy; left never moves back
            }
            lastSeen.put(chars[right], right);
            best = Math.max(best, right - left + 1);
        }
        return best;
    }
    // endregion variable

    // region shrink
    /**
     * O(n): length of the shortest run whose sum is at least {@code target}, or 0 if none.
     * Works only for positive values: then growing the window can only raise the sum and
     * shrinking it can only lower it, which is what makes the window valid.
     */
    public static int shortestRunWithSumAtLeast(int[] values, long target) {
        if (target <= 0) {
            throw new IllegalArgumentException("target must be positive, was " + target);
        }
        int left = 0;
        long sum = 0;
        int best = Integer.MAX_VALUE;
        for (int right = 0; right < values.length; right++) {
            if (values[right] <= 0) {
                throw new IllegalArgumentException("values must be positive, found " + values[right]);
            }
            sum += values[right];
            while (sum >= target) {        // valid: record it, then try a shorter one
                best = Math.min(best, right - left + 1);
                sum -= values[left];
                left++;
            }
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }
    // endregion shrink

    private static void requireWindowSize(int[] values, int k) {
        if (k < 1 || k > values.length) {
            throw new IllegalArgumentException(
                    "k must be between 1 and " + values.length + " (the number of values), was " + k);
        }
    }
}
