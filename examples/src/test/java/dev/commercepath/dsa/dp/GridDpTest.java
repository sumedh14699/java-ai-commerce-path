package dev.commercepath.dsa.dp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/dp-2d.test.ts. */
class GridDpTest {

    @Test
    void findsALongestCommonSubsequence() {
        assertThat(GridDp.longestCommonSubsequence("ABCBDAB", "BDCABA")).hasSize(4);
        assertThat(GridDp.longestCommonSubsequence("CART", "CHART")).isEqualTo("CART");
        assertThat(GridDp.longestCommonSubsequence("", "ABC")).isEmpty();
        assertThat(GridDp.longestCommonSubsequence("AAAA", "AA")).isEqualTo("AA");
        Random random = new Random(181);
        for (int round = 0; round < 300; round++) {
            String a = randomWord(random, 9);
            String b = randomWord(random, 9);
            String common = GridDp.longestCommonSubsequence(a, b);
            assertThat(common).hasSize(GridDp.lcsByRecursion(a, b));
            assertThat(isSubsequence(common, a) && isSubsequence(common, b)).as("%s in %s and %s", common, a, b).isTrue();
        }
        String longA = randomWord(random, 2_000, 2_000);
        String longB = randomWord(random, 2_000, 2_000);
        assertThat(GridDp.longestCommonSubsequence(longA, longB).length()).isBetween(1_000, 2_000);
    }

    @Test
    void measuresEditDistance() {
        assertThat(GridDp.editDistance("kitten", "sitting")).isEqualTo(3);
        assertThat(GridDp.editDistance("shoes", "shoes")).isZero();
        assertThat(GridDp.editDistance("", "abc")).isEqualTo(3);
        assertThat(GridDp.editDistance("act", "cat")).isEqualTo(2);    // a swap costs two edits here
        Random random = new Random(191);
        for (int round = 0; round < 300; round++) {
            String a = randomWord(random, 6);
            String b = randomWord(random, 6);
            int d = GridDp.editDistance(a, b);
            assertThat(d).isEqualTo(byTryingEveryEdit(a, b));
            assertThat(d).isEqualTo(GridDp.editDistance(b, a));
            assertThat(d).isLessThanOrEqualTo(Math.max(a.length(), b.length()));
        }
    }

    @Test
    void countsPathsAroundBlockedCells() {
        assertThat(GridDp.paths(grid("...", "...", "..."))).isEqualTo(6);
        assertThat(GridDp.paths(grid("...", ".#.", "..."))).isEqualTo(2);
        assertThat(GridDp.paths(grid("#.."))).isZero();
        assertThat(GridDp.paths(grid("."))).isOne();
        assertThat(GridDp.paths(new boolean[0][])).isZero();
        Random random = new Random(193);
        for (int round = 0; round < 300; round++) {
            boolean[][] open = new boolean[1 + random.nextInt(5)][1 + random.nextInt(5)];
            for (boolean[] row : open) {
                for (int c = 0; c < row.length; c++) {
                    row[c] = random.nextInt(4) > 0;
                }
            }
            assertThat(GridDp.paths(open)).isEqualTo(walkEveryPath(open, 0, 0));
        }
        assertThat(GridDp.paths(allOpen(34))).isEqualTo(7_219_428_434_016_265_740L);   // 66 choose 33
        assertThatExceptionOfType(ArithmeticException.class).isThrownBy(() -> GridDp.paths(allOpen(35)));   // too many for a long
    }

    @Test
    void packsTheMostValueBothWays() {
        int[] w = {1, 3, 4, 5};
        int[] v = {1, 4, 5, 7};
        assertThat(GridDp.knapsack(w, v, 7)).isEqualTo(9);              // weights 3 + 4
        assertThat(GridDp.knapsackOneRow(w, v, 7)).isEqualTo(9);
        assertThat(GridDp.knapsack(new int[] {}, new int[] {}, 5)).isZero();
        assertThat(GridDp.knapsack(new int[] {6}, new int[] {9}, 5)).isZero();
        assertThat(GridDp.knapsack(new int[] {2, 2}, new int[] {3, 3}, 4)).isEqualTo(6);   // equal items, both used
        Random random = new Random(197);
        for (int round = 0; round < 300; round++) {
            int n = random.nextInt(12);
            int[] weights = random.ints(n, 0, 15).toArray();
            int[] values = random.ints(n, 0, 30).toArray();
            int capacity = random.nextInt(40);
            int expected = byTryingEverySet(weights, values, capacity);
            assertThat(GridDp.knapsack(weights, values, capacity)).isEqualTo(expected);
            assertThat(GridDp.knapsackOneRow(weights, values, capacity)).isEqualTo(expected);
        }
        int[] many = random.ints(100, 1, 500).toArray();
        int[] worth = random.ints(100, 1, 1_000).toArray();
        assertThat(GridDp.knapsackOneRow(many, worth, 10_000)).isEqualTo(GridDp.knapsack(many, worth, 10_000));
    }

    private static boolean[][] allOpen(int size) {
        boolean[][] g = new boolean[size][size];
        for (boolean[] row : g) {
            java.util.Arrays.fill(row, true);
        }
        return g;
    }

    private static boolean[][] grid(String... rows) {
        boolean[][] g = new boolean[rows.length][];
        for (int r = 0; r < rows.length; r++) {
            g[r] = new boolean[rows[r].length()];
            for (int c = 0; c < rows[r].length(); c++) {
                g[r][c] = rows[r].charAt(c) == '.';
            }
        }
        return g;
    }

    private static String randomWord(Random random, int maxLength) {
        return randomWord(random, 0, maxLength);
    }

    private static String randomWord(Random random, int minLength, int maxLength) {
        StringBuilder s = new StringBuilder();
        int length = minLength + random.nextInt(maxLength - minLength + 1);
        for (int i = 0; i < length; i++) {
            s.append((char) ('a' + random.nextInt(3)));
        }
        return s.toString();
    }

    private static boolean isSubsequence(String small, String big) {
        int i = 0;
        for (int j = 0; j < big.length() && i < small.length(); j++) {
            if (small.charAt(i) == big.charAt(j)) {
                i++;
            }
        }
        return i == small.length();
    }

    /** Plain recursion over the three edits, with no table. */
    private static int byTryingEveryEdit(String a, String b) {
        if (a.isEmpty()) {
            return b.length();
        }
        if (b.isEmpty()) {
            return a.length();
        }
        String a1 = a.substring(1);
        String b1 = b.substring(1);
        if (a.charAt(0) == b.charAt(0)) {
            return byTryingEveryEdit(a1, b1);
        }
        return 1 + Math.min(byTryingEveryEdit(a1, b1), Math.min(byTryingEveryEdit(a1, b), byTryingEveryEdit(a, b1)));
    }

    private static long walkEveryPath(boolean[][] open, int r, int c) {
        if (r >= open.length || c >= open[0].length || !open[r][c]) {
            return 0;
        }
        if (r == open.length - 1 && c == open[0].length - 1) {
            return 1;
        }
        return walkEveryPath(open, r + 1, c) + walkEveryPath(open, r, c + 1);
    }

    private static int byTryingEverySet(int[] weights, int[] values, int capacity) {
        int best = 0;
        for (int mask = 0; mask < 1 << weights.length; mask++) {
            int w = 0;
            int v = 0;
            for (int i = 0; i < weights.length; i++) {
                if ((mask & 1 << i) != 0) {
                    w += weights[i];
                    v += values[i];
                }
            }
            if (w <= capacity) {
                best = Math.max(best, v);
            }
        }
        return best;
    }
}
