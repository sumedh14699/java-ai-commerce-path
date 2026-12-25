package dev.commercepath.dsa.stack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/stack.test.ts. */
class StacksTest {

    @Nested
    class Brackets {

        @Test
        void acceptsBalancedText() {
            assertThat(Stacks.isBalanced("{[()()]}")).isTrue();
            assertThat(Stacks.isBalanced("AND(a, OR(b, c))")).isTrue();
        }

        @Test
        void rejectsTheWrongKindOrOrder() {
            assertThat(Stacks.isBalanced("(]")).isFalse();
            assertThat(Stacks.isBalanced("([)]")).isFalse();
        }

        @Test
        void rejectsUnclosedAndUnopened() {
            assertThat(Stacks.isBalanced("((")).isFalse();
            assertThat(Stacks.isBalanced("())")).isFalse();
            assertThat(Stacks.isBalanced(")")).isFalse();
        }

        @Test
        void handlesEmptyAndOneCharacter() {
            assertThat(Stacks.isBalanced("")).isTrue();
            assertThat(Stacks.isBalanced("x")).isTrue();
            assertThat(Stacks.isBalanced("(")).isFalse();
        }

        @Test
        void handlesDeepNesting() {
            String deep = "(".repeat(100_000) + ")".repeat(100_000);
            assertThat(Stacks.isBalanced(deep)).isTrue();  // no recursion, so no StackOverflowError
            assertThat(Stacks.isBalanced(deep + "(")).isFalse();
        }
    }

    @Nested
    class DaysUntilHigher {

        @Test
        void answersEachDay() {
            assertThat(Stacks.daysUntilHigher(new int[] {120, 115, 118, 130, 125, 110, 140, 135}))
                    .containsExactly(3, 1, 1, 3, 2, 1, 0, 0);
        }

        @Test
        void handlesEmptyOneAndEqualPrices() {
            assertThat(Stacks.daysUntilHigher(new int[] {})).isEmpty();
            assertThat(Stacks.daysUntilHigher(new int[] {5})).containsExactly(0);
            assertThat(Stacks.daysUntilHigher(new int[] {5, 5, 5})).containsExactly(0, 0, 0);  // equal is not higher
        }

        @Test
        void handlesFallingAndRisingPrices() {
            assertThat(Stacks.daysUntilHigher(new int[] {5, 4, 3})).containsExactly(0, 0, 0);
            assertThat(Stacks.daysUntilHigher(new int[] {1, 2, 3})).containsExactly(1, 1, 0);
        }

        @Test
        void agreesWithBruteForce() {
            Random random = new Random(13);
            for (int trial = 0; trial < 1_000; trial++) {
                int[] prices = random.ints(random.nextInt(15), 0, 6).toArray();
                assertThat(Stacks.daysUntilHigher(prices)).containsExactly(Stacks.daysUntilHigherBruteForce(prices));
            }
        }

        @Test
        void handlesALargeInput() {
            int[] prices = new int[500_000];
            for (int i = 0; i < prices.length; i++) {
                prices[i] = prices.length - i;   // always falling: every day waits on the stack
            }
            prices[prices.length - 1] = Integer.MAX_VALUE;
            int[] wait = Stacks.daysUntilHigher(prices);
            assertThat(wait[0]).isEqualTo(prices.length - 1);
        }
    }

    /** The second worked problem. It has no visualizer. */
    @Nested
    class LargestRectangle {

        /** O(n^2): every range of bars, with the lowest bar setting the height. */
        private long bruteForce(int[] heights) {
            long best = 0;
            for (int i = 0; i < heights.length; i++) {
                int lowest = Integer.MAX_VALUE;
                for (int j = i; j < heights.length; j++) {
                    lowest = Math.min(lowest, heights[j]);
                    best = Math.max(best, (long) lowest * (j - i + 1));
                }
            }
            return best;
        }

        @Test
        void findsTheLargestRectangle() {
            // Height 3 across the bars 4, 5 and 3.
            assertThat(Stacks.largestRectangle(new int[] {2, 4, 5, 3, 1, 3})).isEqualTo(9);
        }

        @Test
        void handlesEmptyAndOne() {
            assertThat(Stacks.largestRectangle(new int[] {})).isZero();
            assertThat(Stacks.largestRectangle(new int[] {7})).isEqualTo(7);
            assertThat(Stacks.largestRectangle(new int[] {0})).isZero();
        }

        @Test
        void handlesEqualHeights() {
            assertThat(Stacks.largestRectangle(new int[] {3, 3, 3, 3})).isEqualTo(12);
            assertThat(Stacks.largestRectangle(new int[] {2, 1, 2})).isEqualTo(3);
            assertThat(Stacks.largestRectangle(new int[] {4, 2, 4, 2, 4})).isEqualTo(10);
        }

        @Test
        void handlesRisingAndFallingHeights() {
            assertThat(Stacks.largestRectangle(new int[] {1, 2, 3, 4, 5})).isEqualTo(9);
            assertThat(Stacks.largestRectangle(new int[] {5, 4, 3, 2, 1})).isEqualTo(9);
        }

        @Test
        void doesNotOverflow() {
            assertThat(Stacks.largestRectangle(new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE}))
                    .isEqualTo(2L * Integer.MAX_VALUE);
        }

        @Test
        void rejectsANegativeHeight() {
            assertThatThrownBy(() -> Stacks.largestRectangle(new int[] {1, -1}))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void agreesWithBruteForce() {
            Random random = new Random(19);
            for (int trial = 0; trial < 2_000; trial++) {
                int[] heights = random.ints(random.nextInt(15), 0, 8).toArray();
                assertThat(Stacks.largestRectangle(heights)).isEqualTo(bruteForce(heights));
            }
        }

        @Test
        void handlesALargeInput() {
            int n = 500_000;
            int[] heights = new int[n];
            for (int i = 0; i < n; i++) {
                heights[i] = n - i;   // always falling
            }
            // Height h covers the first n - h + 1 bars; h * (n - h + 1) is largest at h = 250,000.
            assertThat(Stacks.largestRectangle(heights)).isEqualTo(250_000L * 250_001);
        }
    }
}
