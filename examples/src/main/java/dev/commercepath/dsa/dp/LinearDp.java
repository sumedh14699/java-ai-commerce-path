package dev.commercepath.dsa.dp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Dynamic programming on a line: the answer for position i is built from answers for earlier
 * positions, each worked out once and kept in a table.
 */
public final class LinearDp {

    private LinearDp() {
    }

    // region brute-force
    /** Ways to climb n steps taking 1 or 2 at a time, by plain recursion: the same calls repeat, so O(2^n). */
    public static long waysByRecursion(int n) {
        if (n <= 1) {
            return 1;
        }
        return waysByRecursion(n - 1) + waysByRecursion(n - 2);
    }
    // endregion brute-force

    // region memo
    /** The same recursion, but each answer is stored the first time and looked up after that: O(n). */
    public static long waysWithMemo(int n) {
        check(n);
        long[] memo = new long[n + 1];
        Arrays.fill(memo, -1);
        return ways(n, memo);
    }

    private static long ways(int n, long[] memo) {
        if (n <= 1) {
            return 1;
        }
        if (memo[n] < 0) {
            memo[n] = Math.addExact(ways(n - 1, memo), ways(n - 2, memo));
        }
        return memo[n];
    }
    // endregion memo

    // region table
    /** Bottom-up: fill the table from the smallest case, so no recursion at all. */
    public static long waysWithTable(int n) {
        check(n);
        long[] ways = new long[Math.max(2, n + 1)];
        ways[0] = 1;                                    // one way to climb nothing: do nothing
        ways[1] = 1;
        for (int i = 2; i <= n; i++) {
            ways[i] = Math.addExact(ways[i - 1], ways[i - 2]);   // last move was 1 step, or 2
        }
        return ways[n];
    }

    /** Each entry only needs the two before it, so two variables are enough: O(1) space. */
    public static long ways(int n) {
        check(n);
        long before = 1;                                // ways(i - 2)
        long last = 1;                                  // ways(i - 1)
        for (int i = 2; i <= n; i++) {
            long next = Math.addExact(last, before);
            before = last;
            last = next;
        }
        return last;
    }
    // endregion table

    private static void check(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("steps must not be negative: " + n);
        }
    }

    // region robber
    /** The most value from items in a row when no two neighbours may both be taken. */
    public static long bestWithoutNeighbours(int[] values) {
        long skipLast = 0;                              // best for the items before the previous one
        long best = 0;                                  // best for the items so far
        for (int v : values) {
            long take = skipLast + v;                   // take this one: the previous must be skipped
            skipLast = best;
            best = Math.max(best, take);                // or skip this one and keep the best so far
        }
        return best;
    }
    // endregion robber

    // region coins
    /** Fewest coins that add up to amount, each coin usable any number of times; -1 if impossible. */
    public static int fewestCoins(int[] coins, int amount) {
        for (int c : coins) {
            if (c <= 0) {
                throw new IllegalArgumentException("coins must be positive: " + c);
            }
        }
        int[] fewest = new int[amount + 1];
        Arrays.fill(fewest, Integer.MAX_VALUE);         // MAX_VALUE: not reachable (yet)
        fewest[0] = 0;
        for (int a = 1; a <= amount; a++) {
            for (int c : coins) {
                if (c <= a && fewest[a - c] != Integer.MAX_VALUE) {
                    fewest[a] = Math.min(fewest[a], fewest[a - c] + 1);   // c is the last coin
                }
            }
        }
        return fewest[amount] == Integer.MAX_VALUE ? -1 : fewest[amount];
    }
    // endregion coins

    // region lis
    /** Length of the longest strictly increasing subsequence, in O(n²): the longest one ending at each index. */
    public static int longestIncreasing(int[] values) {
        int[] endingAt = new int[values.length];
        int best = 0;
        for (int i = 0; i < values.length; i++) {
            endingAt[i] = 1;                            // the value on its own
            for (int j = 0; j < i; j++) {
                if (values[j] < values[i]) {
                    endingAt[i] = Math.max(endingAt[i], endingAt[j] + 1);
                }
            }
            best = Math.max(best, endingAt[i]);
        }
        return best;
    }

    /** The same length in O(n log n): tails[k] is the smallest value that ends an increasing subsequence of length k + 1. */
    public static int longestIncreasingFast(int[] values) {
        List<Integer> tails = new ArrayList<>();
        for (int v : values) {
            int lo = 0;
            int hi = tails.size();
            while (lo < hi) {                           // first tail >= v (see the binary search lesson)
                int mid = (lo + hi) >>> 1;
                if (tails.get(mid) < v) {
                    lo = mid + 1;
                } else {
                    hi = mid;
                }
            }
            if (lo == tails.size()) {
                tails.add(v);                           // v extends the longest subsequence so far
            } else {
                tails.set(lo, v);                       // v is a smaller end for length lo + 1
            }
        }
        return tails.size();
    }
    // endregion lis
}
