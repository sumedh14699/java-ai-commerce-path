package dev.commercepath.dsa.binarysearch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/binary-search.test.ts. */
class BinarySearchTest {

    private static final int[] PRICES = {99, 149, 199, 249, 299, 349, 399, 449};

    @Nested
    class Find {

        @Test
        void findsPresentValues() {
            for (int i = 0; i < PRICES.length; i++) {
                assertThat(BinarySearch.indexOf(PRICES, PRICES[i])).isEqualTo(i);
            }
        }

        @Test
        void returnsMinusOneWhenAbsent() {
            assertThat(BinarySearch.indexOf(PRICES, 300)).isEqualTo(-1);
            assertThat(BinarySearch.indexOf(PRICES, 1)).isEqualTo(-1);
            assertThat(BinarySearch.indexOf(PRICES, 1_000)).isEqualTo(-1);
        }

        @Test
        void handlesEmptyAndOneElement() {
            assertThat(BinarySearch.indexOf(new int[] {}, 5)).isEqualTo(-1);
            assertThat(BinarySearch.indexOf(new int[] {5}, 5)).isZero();
            assertThat(BinarySearch.indexOf(new int[] {5}, 4)).isEqualTo(-1);
        }

        @Test
        void findsSomeCopyOfADuplicate() {
            int[] values = {1, 2, 2, 2, 3};
            assertThat(values[BinarySearch.indexOf(values, 2)]).isEqualTo(2);
        }

        @Test
        void agreesWithTheJdk() {
            Random random = new Random(21);
            for (int trial = 0; trial < 1_000; trial++) {
                int[] values = random.ints(random.nextInt(20), 0, 1_000).distinct().sorted().toArray();
                int target = random.nextInt(1_000);
                int jdk = Arrays.binarySearch(values, target);
                assertThat(BinarySearch.indexOf(values, target)).isEqualTo(jdk >= 0 ? jdk : -1);
            }
        }
    }

    @Nested
    class FirstAtLeast {

        @Test
        void findsTheInsertionPoint() {
            assertThat(BinarySearch.firstAtLeast(PRICES, 250)).isEqualTo(4);   // 299 is the first >= 250
            assertThat(BinarySearch.firstAtLeast(PRICES, 249)).isEqualTo(3);   // equal counts
            assertThat(BinarySearch.firstAtLeast(PRICES, 1)).isZero();
            assertThat(BinarySearch.firstAtLeast(PRICES, 500)).isEqualTo(PRICES.length);
        }

        @Test
        void findsTheFirstCopyOfADuplicate() {
            assertThat(BinarySearch.firstAtLeast(new int[] {1, 2, 2, 2, 3}, 2)).isEqualTo(1);
            assertThat(BinarySearch.firstAtLeast(new int[] {7, 7, 7}, 7)).isZero();
        }

        @Test
        void handlesEmptyAndOneElement() {
            assertThat(BinarySearch.firstAtLeast(new int[] {}, 5)).isZero();
            assertThat(BinarySearch.firstAtLeast(new int[] {5}, 5)).isZero();
            assertThat(BinarySearch.firstAtLeast(new int[] {5}, 6)).isEqualTo(1);
        }

        @Test
        void matchesTheJdkInsertionPointForAbsentValues() {
            Random random = new Random(34);
            for (int trial = 0; trial < 1_000; trial++) {
                int[] values = random.ints(random.nextInt(20), 0, 50).sorted().toArray();
                int target = random.nextInt(50);
                int expected = 0;
                while (expected < values.length && values[expected] < target) {
                    expected++;
                }
                assertThat(BinarySearch.firstAtLeast(values, target)).isEqualTo(expected);
                int jdk = Arrays.binarySearch(values, target);
                if (jdk < 0) {
                    assertThat(BinarySearch.firstAtLeast(values, target)).isEqualTo(-(jdk + 1));
                }
            }
        }
    }

    // region overflow
    @Test
    void midpointDoesNotOverflow() {
        // lo + hi passes Integer.MAX_VALUE once an array has more than about 2^30 elements: over 4 GB
        // as an int[], too big for a unit test. So this checks the midpoint arithmetic on such indices.
        int lo = 1_500_000_000;
        int hi = 2_000_000_000;
        assertThat(lo + hi).isNegative();                       // the classic bug
        assertThat((lo + hi) >>> 1).isEqualTo(1_750_000_000);   // the fix
        assertThat(lo + (hi - lo) / 2).isEqualTo(1_750_000_000);
    }
    // endregion overflow

    @Test
    void searchesAMillionValues() {
        int[] values = new int[1_000_000];
        for (int i = 0; i < values.length; i++) {
            values[i] = i * 2;
        }
        assertThat(BinarySearch.indexOf(values, 1_999_998)).isEqualTo(999_999);
        assertThat(BinarySearch.indexOf(values, 1_999_999)).isEqualTo(-1);
        assertThat(BinarySearch.firstAtLeast(values, 1_999_999)).isEqualTo(1_000_000);
    }

    @Test
    void searchesAnAnswerSpace() {
        // The smallest whole number whose square is at least 2,000,000: 1415 (1414^2 = 1,999,396).
        assertThat(BinarySearch.smallestPassing(0, 2_000_000, v -> v * v >= 2_000_000)).isEqualTo(1415);
        assertThat(BinarySearch.smallestPassing(1, 10, v -> false)).isEqualTo(11);
        assertThat(BinarySearch.smallestPassing(1, 10, v -> true)).isEqualTo(1);
    }
}
