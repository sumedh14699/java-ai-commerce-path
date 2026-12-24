package dev.commercepath.dsa.dp;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Some products ship only in fixed pack sizes, such as boxes of 6, 10 and 25. To send exactly the
 * units ordered in the fewest packs is the coin change problem, and taking the biggest pack first
 * can miss the answer.
 */
public final class PackSizes {

    /** A table of this many entries is a few megabytes; past it, ask whether exact packing is the real need. */
    public static final int MAX_UNITS = 1_000_000;

    private PackSizes() {
    }

    // region model
    /** How many of each pack size to send, keyed by size, and the number of packs in all. */
    public record Shipment(Map<Integer, Integer> packs, int packCount) {
    }
    // endregion model

    // region greedy
    /** Biggest pack first, as many as fit. Fast, and wrong for some pack sizes. */
    public static Optional<Shipment> biggestFirst(int[] sizes, int units) {
        int[] sorted = checked(sizes, units);
        Map<Integer, Integer> packs = new TreeMap<>();
        int left = units;
        int count = 0;
        for (int i = sorted.length - 1; i >= 0 && left > 0; i--) {
            int n = left / sorted[i];
            if (n > 0) {
                packs.put(sorted[i], n);
                left -= n * sorted[i];
                count += n;
            }
        }
        return left == 0 ? Optional.of(new Shipment(packs, count)) : Optional.empty();
    }
    // endregion greedy

    // region fewest
    public static Optional<Shipment> fewestPacks(int[] sizes, int units) {
        int[] sorted = checked(sizes, units);
        int[] fewest = new int[units + 1];              // fewest[u]: fewest packs for exactly u units
        int[] lastPack = new int[units + 1];            // the pack added last on that best way
        Arrays.fill(fewest, Integer.MAX_VALUE);
        fewest[0] = 0;
        for (int u = 1; u <= units; u++) {
            for (int size : sorted) {
                if (size > u) {
                    break;                              // sorted: every later size is bigger too
                }
                if (fewest[u - size] != Integer.MAX_VALUE && fewest[u - size] + 1 < fewest[u]) {
                    fewest[u] = fewest[u - size] + 1;
                    lastPack[u] = size;
                }
            }
        }
        if (fewest[units] == Integer.MAX_VALUE) {
            return Optional.empty();                    // no mix of packs makes exactly this many
        }
        Map<Integer, Integer> packs = new TreeMap<>();
        for (int u = units; u > 0; u -= lastPack[u]) {  // walk back through the choices
            packs.merge(lastPack[u], 1, Integer::sum);
        }
        return Optional.of(new Shipment(packs, fewest[units]));
    }
    // endregion fewest

    private static int[] checked(int[] sizes, int units) {
        if (units < 0 || units > MAX_UNITS) {
            throw new IllegalArgumentException("units must be from 0 to " + MAX_UNITS + ": " + units);
        }
        int[] sorted = Arrays.stream(sizes).distinct().sorted().toArray();
        if (sorted.length == 0 || sorted[0] <= 0) {
            throw new IllegalArgumentException("Need at least one pack size, and every size above 0");
        }
        return sorted;
    }
}
