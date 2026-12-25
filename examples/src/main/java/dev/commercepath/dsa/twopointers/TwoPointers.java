package dev.commercepath.dsa.twopointers;

import java.util.Optional;

/**
 * Two pointer templates. Two indices move through the input, and every step moves
 * one of them, so the work is O(n). Sorted input is what lets a pointer move
 * safely: it tells you which side cannot hold the answer.
 */
public final class TwoPointers {

    private TwoPointers() {
    }

    /** Two indices, {@code left < right}. */
    public record Pair(int left, int right) {
    }

    // region brute-force
    /** O(n^2): try every pair. Works on any input, sorted or not. */
    public static Optional<Pair> pairWithSumBruteForce(int[] values, long target) {
        for (int i = 0; i < values.length; i++) {
            for (int j = i + 1; j < values.length; j++) {
                if ((long) values[i] + values[j] == target) {
                    return Optional.of(new Pair(i, j));
                }
            }
        }
        return Optional.empty();
    }
    // endregion brute-force

    // region pair-sum
    /** O(n), O(1) space, for values sorted in ascending order. */
    public static Optional<Pair> pairWithSum(int[] sorted, long target) {
        int left = 0;
        int right = sorted.length - 1;
        while (left < right) {
            long sum = (long) sorted[left] + sorted[right];
            if (sum == target) {
                return Optional.of(new Pair(left, right));
            }
            if (sum < target) {
                left++;    // sorted[left] is too small even with the largest partner left
            } else {
                right--;   // sorted[right] is too big even with the smallest partner left
            }
        }
        return Optional.empty();
    }
    // endregion pair-sum

    // region dedupe
    /**
     * O(n), O(1) space: removes repeats from a sorted array in place and returns how many
     * distinct values there are. They end up in positions 0 to the result minus one. The
     * {@code write} pointer trails the {@code read} pointer and only moves for a new value.
     */
    public static int removeDuplicates(int[] sorted) {
        if (sorted.length == 0) {
            return 0;
        }
        int write = 1;
        for (int read = 1; read < sorted.length; read++) {
            if (sorted[read] != sorted[write - 1]) {
                sorted[write] = sorted[read];
                write++;
            }
        }
        return write;
    }
    // endregion dedupe

    // region three-way
    /** Where the middle and right groups start after a three-way partition. */
    public record Bounds(int equalStart, int greaterStart) {
    }

    /**
     * O(n), O(1) space: puts values below the pivot first, then values equal
     * to it, then values above it. The order inside a group is not kept.
     * Invariant: [0, low) is below, [low, mid) is equal, [mid, high] has not
     * been looked at, and (high, end) is above.
     */
    public static Bounds partitionThreeWay(int[] values, int pivot) {
        int low = 0;
        int mid = 0;
        int high = values.length - 1;
        while (mid <= high) {
            if (values[mid] < pivot) {
                swap(values, low, mid);
                low++;
                mid++;      // the value from low was equal, or it was mid
            } else if (values[mid] > pivot) {
                swap(values, mid, high);
                high--;     // mid stays: the value from high is new
            } else {
                mid++;
            }
        }
        return new Bounds(low, mid);
    }

    private static void swap(int[] values, int i, int j) {
        int kept = values[i];
        values[i] = values[j];
        values[j] = kept;
    }
    // endregion three-way
}
