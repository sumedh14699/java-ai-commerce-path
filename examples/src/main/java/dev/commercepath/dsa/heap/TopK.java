package dev.commercepath.dsa.heap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Top K with a small heap, and a running median with two heaps. */
public final class TopK {

    private TopK() {
    }

    // region brute-force
    /** Sort everything, keep k: O(n log n) time and O(n) extra space. */
    public static List<Integer> largestBySorting(int[] values, int k) {
        requireK(k);
        int[] sorted = values.clone();
        Arrays.sort(sorted);
        List<Integer> out = new ArrayList<>();
        for (int i = sorted.length - 1; i >= 0 && out.size() < k; i--) {
            out.add(sorted[i]);
        }
        return out;
    }
    // endregion brute-force

    // region top-k
    /** The k largest values, largest first: O(n log k) time and O(k) space. */
    public static List<Integer> largest(int[] values, int k) {
        requireK(k);
        // A min-heap: its head is the smallest of the k values kept so far, the first to go.
        PriorityQueue<Integer> kept = new PriorityQueue<>();
        for (int v : values) {
            if (kept.size() < k) {
                kept.add(v);
            } else if (k > 0 && v > kept.peek()) {   // beats the weakest one kept
                kept.poll();
                kept.add(v);
            }
        }
        List<Integer> out = new ArrayList<>(kept);   // heap order, not sorted
        out.sort(Comparator.reverseOrder());
        return out;
    }
    // endregion top-k

    private static void requireK(int k) {
        if (k < 0) {
            throw new IllegalArgumentException("k must not be negative, got " + k);
        }
    }

    // region median
    /** The median of every value added so far. add is O(log n); median is O(1). */
    public static final class RunningMedian {
        private final PriorityQueue<Integer> lower = new PriorityQueue<>(Collections.reverseOrder()); // max-heap
        private final PriorityQueue<Integer> upper = new PriorityQueue<>();                           // min-heap

        public void add(int value) {
            if (lower.isEmpty() || value <= lower.peek()) {
                lower.add(value);
            } else {
                upper.add(value);
            }
            // Keep the halves equal, or the lower half one bigger.
            if (lower.size() > upper.size() + 1) {
                upper.add(lower.poll());
            } else if (upper.size() > lower.size()) {
                lower.add(upper.poll());
            }
        }

        public double median() {
            if (lower.isEmpty()) {
                throw new IllegalStateException("No values yet");
            }
            if (lower.size() > upper.size()) {
                return lower.peek();
            }
            return ((long) lower.peek() + upper.peek()) / 2.0;   // long: two big ints can overflow
        }
    }
    // endregion median
}
