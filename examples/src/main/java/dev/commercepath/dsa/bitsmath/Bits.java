package dev.commercepath.dsa.bitsmath;

import java.util.ArrayList;
import java.util.List;

/**
 * Bit tricks on {@code int}: 32 bits in two's complement, where the top bit means negative. Every
 * method here works for negative numbers too, and the tests check each against a plain loop.
 */
public final class Bits {

    /** Listing every subset of more items than this would take too long. */
    public static final int MAX_SUBSET_ITEMS = 20;

    private Bits() {
    }

    // region brute-force
    /** Tests all 32 positions: always 32 steps, however few bits are set. */
    public static int countByEveryPosition(int x) {
        int count = 0;
        for (int i = 0; i < 32; i++) {
            if ((x >>> i & 1) == 1) {                   // >>> shifts in zeros, so the sign bit is just bit 31
                count++;
            }
        }
        return count;
    }
    // endregion brute-force

    // region tricks
    public static boolean has(int mask, int bit) {
        return (mask & 1 << checked(bit)) != 0;
    }

    public static int set(int mask, int bit) {
        return mask | 1 << checked(bit);
    }

    public static int clear(int mask, int bit) {
        return mask & ~(1 << checked(bit));
    }

    public static int toggle(int mask, int bit) {
        return mask ^ 1 << checked(bit);
    }

    /** Only the lowest set bit of x, or 0. In two's complement, -x flips every bit above it. */
    public static int lowestBit(int x) {
        return x & -x;
    }

    /** A power of two has exactly one bit set, and x - 1 clears it and sets every bit below. */
    public static boolean isPowerOfTwo(int x) {
        return x > 0 && (x & (x - 1)) == 0;
    }

    /** Java uses only the low five bits of a shift distance, so 1 << 32 is 1. Refuse it instead. */
    private static int checked(int bit) {
        if (bit < 0 || bit > 31) {
            throw new IllegalArgumentException("An int has bits 0 to 31: " + bit);
        }
        return bit;
    }
    // endregion tricks

    // region count
    /** x & (x - 1) clears the lowest set bit, so this loops once per set bit. */
    public static int countSetBits(int x) {
        int count = 0;
        while (x != 0) {
            x &= x - 1;
            count++;
        }
        return count;
    }
    // endregion count

    // region single
    /** Every value appears twice except one. x ^ x is 0 and x ^ 0 is x, so the pairs cancel out. */
    public static int single(int[] values) {
        if (values.length % 2 == 0) {
            throw new IllegalArgumentException("Pairs plus one single value make an odd count: " + values.length);
        }
        int result = 0;
        for (int v : values) {
            result ^= v;
        }
        return result;
    }
    // endregion single

    // region add
    /** a + b without +. XOR adds each column with no carry; AND finds the carries; << moves them left. */
    public static int add(int a, int b) {
        while (b != 0) {
            int carry = (a & b) << 1;
            a ^= b;
            b = carry;                                  // shifts out of the top after at most 32 rounds
        }
        return a;
    }
    // endregion add

    // region range-and
    /** The AND of every number from lo to hi. Below the common prefix, some number has a 0 in each column. */
    public static int andOfRange(int lo, int hi) {
        if (lo < 0 || hi < lo) {
            throw new IllegalArgumentException("Need 0 <= lo <= hi: " + lo + ", " + hi);
        }
        int shift = 0;
        while (lo != hi) {
            lo >>= 1;
            hi >>= 1;
            shift++;
        }
        return lo << shift;
    }
    // endregion range-and

    // region subsets
    /** Every subset as a mask from 0 to 2^n - 1: bit i set means item i is in. */
    public static <T> List<List<T>> subsets(List<T> items) {
        int n = items.size();
        if (n > MAX_SUBSET_ITEMS) {
            throw new IllegalArgumentException("Too many items to list every subset: " + n);
        }
        List<List<T>> all = new ArrayList<>(1 << n);
        for (int mask = 0; mask < 1 << n; mask++) {
            List<T> subset = new ArrayList<>(Integer.bitCount(mask));
            for (int i = 0; i < n; i++) {
                if ((mask >> i & 1) == 1) {
                    subset.add(items.get(i));
                }
            }
            all.add(subset);
        }
        return all;
    }
    // endregion subsets
}
