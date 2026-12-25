package dev.commercepath.dsa.hashing;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Hashing templates. A hash map or set answers "have I seen this?" or "how many
 * of these so far?" in constant time on average, which turns many O(n^2) scans
 * into one O(n) pass.
 */
public final class Hashing {

    private Hashing() {
    }

    /** Two indices, {@code first < second}. */
    public record Pair(int first, int second) {
    }

    // region brute-force
    /** O(n^2): try every pair. */
    public static Optional<Pair> twoSumBruteForce(int[] values, int target) {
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

    // region two-sum
    /** O(n) on average: for each value, ask the map whether its partner was seen earlier. */
    public static Optional<Pair> twoSum(int[] values, int target) {
        Map<Long, Integer> indexOf = HashMap.newHashMap(values.length);
        for (int i = 0; i < values.length; i++) {
            long partner = (long) target - values[i];   // long: target - value can overflow an int
            Integer j = indexOf.get(partner);
            if (j != null) {
                return Optional.of(new Pair(j, i));
            }
            indexOf.putIfAbsent((long) values[i], i);   // keep the first index of each value
        }
        return Optional.empty();
    }
    // endregion two-sum

    // region duplicates
    /** O(n) on average: the first ID that appears a second time, if any. */
    public static Optional<String> firstRepeat(Iterable<String> ids) {
        Set<String> seen = new HashSet<>();
        for (String id : ids) {
            if (!seen.add(id)) {        // add returns false when the set already had it
                return Optional.of(id);
            }
        }
        return Optional.empty();
    }
    // endregion duplicates

    // region prefix-count
    /**
     * O(n) on average: how many contiguous runs add up to exactly {@code target}. Works with
     * negative values too, where a sliding window does not. A run (i, j] sums to target when
     * prefix[j] - prefix[i] == target, so count earlier prefixes equal to prefix[j] - target.
     */
    public static long countRunsWithSum(int[] values, long target) {
        Map<Long, Integer> prefixCount = new HashMap<>();
        prefixCount.put(0L, 1);            // the empty prefix, so runs starting at index 0 count
        long prefix = 0;
        long runs = 0;
        for (int value : values) {
            prefix += value;
            runs += prefixCount.getOrDefault(prefix - target, 0);
            prefixCount.merge(prefix, 1, Integer::sum);
        }
        return runs;
    }
    // endregion prefix-count

    // region divisible-pairs
    /**
     * O(n) on average: how many pairs i < j have a sum divisible by k. Two
     * values pair up when their remainders add up to 0 or k, so the map
     * holds remainder -> how many values seen so far had it.
     */
    public static long pairsDivisibleBy(int[] values, int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("k must be positive: " + k);
        }
        Map<Integer, Integer> seen = new HashMap<>();
        long pairs = 0;                       // up to n(n-1)/2: too big for int
        for (int value : values) {
            int remainder = Math.floorMod(value, k);    // 0 to k-1, never < 0
            int partner = remainder == 0 ? 0 : k - remainder;
            pairs += seen.getOrDefault(partner, 0);     // look up, then store
            seen.merge(remainder, 1, Integer::sum);
        }
        return pairs;
    }
    // endregion divisible-pairs
}
