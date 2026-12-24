package dev.commercepath.dsa.dp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/dp-1d.test.ts. */
class LinearDpTest {

    @Test
    void countsWaysToClimbEveryWay() {
        long[] expected = {1, 1, 2, 3, 5, 8, 13, 21, 34, 55};
        for (int n = 0; n < expected.length; n++) {
            assertThat(LinearDp.waysByRecursion(n)).isEqualTo(expected[n]);
            assertThat(LinearDp.waysWithMemo(n)).isEqualTo(expected[n]);
            assertThat(LinearDp.waysWithTable(n)).isEqualTo(expected[n]);
            assertThat(LinearDp.ways(n)).isEqualTo(expected[n]);
        }
        for (int n = 10; n <= 30; n++) {
            assertThat(LinearDp.ways(n)).isEqualTo(LinearDp.waysByRecursion(n));
        }
    }

    @Test
    void reachesTheLargestCountALongHoldsAndNoFurther() {
        assertThat(LinearDp.ways(91)).isEqualTo(7_540_113_804_746_346_429L);
        assertThat(LinearDp.waysWithMemo(91)).isEqualTo(7_540_113_804_746_346_429L);
        assertThatExceptionOfType(ArithmeticException.class).isThrownBy(() -> LinearDp.ways(92));
        assertThatExceptionOfType(ArithmeticException.class).isThrownBy(() -> LinearDp.waysWithTable(92));
        assertThatIllegalArgumentException().isThrownBy(() -> LinearDp.ways(-1));
    }

    @Test
    void picksTheBestItemsWithNoTwoNeighbours() {
        assertThat(LinearDp.bestWithoutNeighbours(new int[] {6, 9, 7, 2, 1, 8})).isEqualTo(21);   // 6 + 7 + 8; taking the largest first gives 19
        assertThat(LinearDp.bestWithoutNeighbours(new int[] {})).isZero();
        assertThat(LinearDp.bestWithoutNeighbours(new int[] {5})).isEqualTo(5);
        assertThat(LinearDp.bestWithoutNeighbours(new int[] {4, 4, 4, 4})).isEqualTo(8);
        Random random = new Random(151);
        for (int round = 0; round < 300; round++) {
            int[] values = random.ints(random.nextInt(14), 0, 100).toArray();
            assertThat(LinearDp.bestWithoutNeighbours(values)).isEqualTo(bestByTryingEverySet(values));
        }
        int[] many = new int[1_000_000];
        java.util.Arrays.fill(many, 3);
        assertThat(LinearDp.bestWithoutNeighbours(many)).isEqualTo(1_500_000L);
    }

    @Test
    void findsTheFewestCoins() {
        assertThat(LinearDp.fewestCoins(new int[] {1, 5, 6}, 11)).isEqualTo(2);    // 5 + 6
        assertThat(LinearDp.fewestCoins(new int[] {2}, 3)).isEqualTo(-1);
        assertThat(LinearDp.fewestCoins(new int[] {3, 3, 7}, 0)).isZero();
        assertThat(LinearDp.fewestCoins(new int[] {}, 4)).isEqualTo(-1);
        assertThatIllegalArgumentException().isThrownBy(() -> LinearDp.fewestCoins(new int[] {0, 1}, 4));
        Random random = new Random(157);
        for (int round = 0; round < 300; round++) {
            int[] coins = random.ints(1 + random.nextInt(4), 1, 12).toArray();
            int amount = random.nextInt(40);
            assertThat(LinearDp.fewestCoins(coins, amount)).isEqualTo(fewestByTryingEveryMix(coins, amount, 0));
        }
        assertThat(LinearDp.fewestCoins(new int[] {7, 11, 13}, 1_000_000)).isEqualTo(76_924);
    }

    @Test
    void measuresTheLongestIncreasingSubsequenceBothWays() {
        assertThat(LinearDp.longestIncreasing(new int[] {6, 2, 8, 3, 7, 4, 9, 1})).isEqualTo(4);       // 2 3 4 9
        assertThat(LinearDp.longestIncreasing(new int[] {3, 1, 4, 1, 5})).isEqualTo(3);              // 3 4 5, the lesson's example
        assertThat(LinearDp.longestIncreasing(new int[] {})).isZero();
        assertThat(LinearDp.longestIncreasing(new int[] {7, 7, 7})).isOne();                          // strictly
        Random random = new Random(163);
        for (int round = 0; round < 300; round++) {
            int[] values = random.ints(random.nextInt(13), 0, 10).toArray();
            int expected = longestByTryingEverySubsequence(values);
            assertThat(LinearDp.longestIncreasing(values)).isEqualTo(expected);
            assertThat(LinearDp.longestIncreasingFast(values)).isEqualTo(expected);
        }
        int[] big = random.ints(3_000, 0, 1_000).toArray();
        assertThat(LinearDp.longestIncreasingFast(big)).isEqualTo(LinearDp.longestIncreasing(big));
    }

    private static long bestByTryingEverySet(int[] values) {
        long best = 0;
        for (int mask = 0; mask < 1 << values.length; mask++) {
            if ((mask & mask >> 1) != 0) {
                continue;                               // two neighbours taken
            }
            long total = 0;
            for (int i = 0; i < values.length; i++) {
                if ((mask & 1 << i) != 0) {
                    total += values[i];
                }
            }
            best = Math.max(best, total);
        }
        return best;
    }

    /** Try every count of coins[i] from i onwards: plain search, no table. -1 if impossible. */
    private static int fewestByTryingEveryMix(int[] coins, int amount, int i) {
        if (amount == 0) {
            return 0;
        }
        if (i == coins.length) {
            return -1;
        }
        int best = -1;
        for (int count = 0; count * coins[i] <= amount; count++) {
            int rest = fewestByTryingEveryMix(coins, amount - count * coins[i], i + 1);
            if (rest >= 0 && (best < 0 || rest + count < best)) {
                best = rest + count;
            }
        }
        return best;
    }

    private static int longestByTryingEverySubsequence(int[] values) {
        int best = 0;
        for (int mask = 0; mask < 1 << values.length; mask++) {
            int last = Integer.MIN_VALUE;
            int length = 0;
            boolean increasing = true;
            for (int i = 0; i < values.length && increasing; i++) {
                if ((mask & 1 << i) != 0) {
                    increasing = values[i] > last;
                    last = values[i];
                    length++;
                }
            }
            if (increasing) {
                best = Math.max(best, length);
            }
        }
        return best;
    }
}
