package dev.commercepath.dsa.binarysearch;

import java.util.function.LongPredicate;

/**
 * Binary search templates over a sorted {@code int[]}. Each step looks at the middle of
 * the range that can still hold the answer and throws away the half that cannot.
 */
public final class BinarySearch {

    private BinarySearch() {
    }

    // region brute-force
    /** O(n): check every value. Works on unsorted input too. */
    public static int indexOfLinear(int[] sorted, int target) {
        for (int i = 0; i < sorted.length; i++) {
            if (sorted[i] == target) {
                return i;
            }
        }
        return -1;
    }
    // endregion brute-force

    // region find
    /** O(log n): the index of some element equal to target, or -1. Which duplicate is not defined. */
    public static int indexOf(int[] sorted, int target) {
        int lo = 0;
        int hi = sorted.length - 1;          // the answer, if any, is in [lo, hi]
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;       // unsigned shift: no overflow even near Integer.MAX_VALUE
            if (sorted[mid] == target) {
                return mid;
            } else if (sorted[mid] < target) {
                lo = mid + 1;                // mid and everything left of it are too small
            } else {
                hi = mid - 1;                // mid and everything right of it are too big
            }
        }
        return -1;
    }
    // endregion find

    // region first-at-least
    /**
     * O(log n): the first index whose value is at least target, or {@code sorted.length}
     * when every value is smaller. This is the insertion point, and with duplicates it
     * finds the first copy.
     */
    public static int firstAtLeast(int[] sorted, int target) {
        int lo = 0;
        int hi = sorted.length;              // the answer is in [lo, hi]; hi = length means "none"
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted[mid] >= target) {
                hi = mid;                    // mid could be the answer: keep it
            } else {
                lo = mid + 1;                // mid is too small: drop it
            }
        }
        return lo;                           // lo == hi
    }
    // endregion first-at-least

    // region answer-space
    /**
     * O(log(hi - lo)) calls: the smallest value in [lo, hi] for which {@code ok} is true,
     * assuming {@code ok} is false and then true as the value grows. Returns hi + 1 when
     * no value passes. The same idea as firstAtLeast, searching numbers instead of an array.
     */
    public static long smallestPassing(long lo, long hi, LongPredicate ok) {
        long left = lo;
        long right = hi + 1;
        while (left < right) {
            long mid = left + (right - left) / 2;
            if (ok.test(mid)) {
                right = mid;
            } else {
                left = mid + 1;
            }
        }
        return left;
    }
    // endregion answer-space
}
