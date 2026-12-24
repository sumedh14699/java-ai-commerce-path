package dev.commercepath.dsa.stack;

import static org.assertj.core.api.Assertions.assertThat;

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
}
