package dev.commercepath.dsa.slidingwindow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/sliding-window.test.ts. */
class SlidingWindowTest {

    @Nested
    class FixedWindow {

        @Test
        void findsTheBestWindow() {
            assertThat(SlidingWindow.maxSumOfK(new int[] {4, 2, 12, 3, 8, 1, 9, 7}, 3)).isEqualTo(23);
        }

        @Test
        void handlesOneElement() {
            assertThat(SlidingWindow.maxSumOfK(new int[] {5}, 1)).isEqualTo(5);
        }

        @Test
        void handlesAllNegativeValues() {
            assertThat(SlidingWindow.maxSumOfK(new int[] {-3, -1, -4, -1, -5}, 2)).isEqualTo(-4);
        }

        @Test
        void handlesDuplicates() {
            assertThat(SlidingWindow.maxSumOfK(new int[] {2, 2, 2, 2}, 2)).isEqualTo(4);
        }

        @Test
        void handlesAWindowAsLargeAsTheInput() {
            assertThat(SlidingWindow.maxSumOfK(new int[] {1, 2, 3}, 3)).isEqualTo(6);
        }

        @Test
        void rejectsImpossibleWindowSizes() {
            assertThatThrownBy(() -> SlidingWindow.maxSumOfK(new int[] {}, 1))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> SlidingWindow.maxSumOfK(new int[] {1, 2}, 0))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> SlidingWindow.maxSumOfK(new int[] {1, 2}, 3))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void doesNotOverflowOnLargeSums() {
            int[] values = new int[100_000];
            java.util.Arrays.fill(values, Integer.MAX_VALUE);
            assertThat(SlidingWindow.maxSumOfK(values, 100_000)).isEqualTo(100_000L * Integer.MAX_VALUE);
        }

        // region random-check
        @Test
        void agreesWithBruteForceOnALargeRandomInput() {
            Random random = new Random(42);
            int[] values = random.ints(100_000, -1000, 1001).toArray();
            for (int k : new int[] {1, 7, 50, 1000}) {
                assertThat(SlidingWindow.maxSumOfK(values, k)).isEqualTo(SlidingWindow.maxSumOfKBruteForce(values, k));
            }
        }
        // endregion random-check
    }

    @Nested
    class LongestUniqueRun {

        @Test
        void handlesEmptyText() {
            assertThat(SlidingWindow.longestUniqueRun("")).isZero();
        }

        @Test
        void handlesOneCharacter() {
            assertThat(SlidingWindow.longestUniqueRun("a")).isEqualTo(1);
        }

        @Test
        void findsRunsBetweenRepeats() {
            assertThat(SlidingWindow.longestUniqueRun("shopshoes")).isEqualTo(5);   // "pshoe"
            assertThat(SlidingWindow.longestUniqueRun("teeth")).isEqualTo(3);       // "eth"
            assertThat(SlidingWindow.longestUniqueRun("dvdf")).isEqualTo(3);
        }

        @Test
        void handlesAllDuplicates() {
            assertThat(SlidingWindow.longestUniqueRun("aaaa")).isEqualTo(1);
        }

        @Test
        void neverMovesLeftBackwards() {
            // When the second 'a' arrives, its earlier copy is already outside the window.
            assertThat(SlidingWindow.longestUniqueRun("abba")).isEqualTo(2);
        }

        @Test
        void countsCodePointsNotChars() {
            // Each emoji is two Java chars but one character.
            assertThat(SlidingWindow.longestUniqueRun("\uD83D\uDE00a\uD83D\uDE00")).isEqualTo(2);
        }

        @Test
        void handlesLongText() {
            String text = "abcdefghij".repeat(10_000);
            assertThat(SlidingWindow.longestUniqueRun(text)).isEqualTo(10);
        }

        @Test
        void agreesWithBruteForceOnRandomText() {
            Random random = new Random(7);
            for (int trial = 0; trial < 500; trial++) {
                StringBuilder text = new StringBuilder();
                int length = random.nextInt(30);
                for (int i = 0; i < length; i++) {
                    text.append((char) ('a' + random.nextInt(5)));
                }
                assertThat(SlidingWindow.longestUniqueRun(text.toString()))
                        .as(text.toString())
                        .isEqualTo(bruteForceLongestUnique(text.toString()));
            }
        }

        private int bruteForceLongestUnique(String text) {
            int best = 0;
            for (int start = 0; start < text.length(); start++) {
                Set<Character> seen = new HashSet<>();
                for (int end = start; end < text.length() && seen.add(text.charAt(end)); end++) {
                    best = Math.max(best, end - start + 1);
                }
            }
            return best;
        }
    }

    @Nested
    class ShortestRunWithSumAtLeast {

        @Test
        void findsTheShortestRun() {
            assertThat(SlidingWindow.shortestRunWithSumAtLeast(new int[] {1, 4, 2, 2, 5, 1, 3}, 9)).isEqualTo(3);   // 2 + 2 + 5
        }

        @Test
        void handlesOneElementThatIsEnough() {
            assertThat(SlidingWindow.shortestRunWithSumAtLeast(new int[] {1, 4, 4}, 4)).isEqualTo(1);
        }

        @Test
        void returnsZeroWhenNoRunIsEnough() {
            assertThat(SlidingWindow.shortestRunWithSumAtLeast(new int[] {1, 1, 1, 1}, 11)).isZero();
            assertThat(SlidingWindow.shortestRunWithSumAtLeast(new int[] {}, 1)).isZero();
        }

        @Test
        void handlesDuplicates() {
            assertThat(SlidingWindow.shortestRunWithSumAtLeast(new int[] {5, 5, 5, 5}, 10)).isEqualTo(2);
        }

        @Test
        void rejectsInputsWhereTheWindowIdeaBreaks() {
            assertThatThrownBy(() -> SlidingWindow.shortestRunWithSumAtLeast(new int[] {1, -2, 3}, 2))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> SlidingWindow.shortestRunWithSumAtLeast(new int[] {1}, 0))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void handlesALargeInput() {
            int[] values = new int[100_000];
            java.util.Arrays.fill(values, 1);
            values[70_000] = 50_000;
            assertThat(SlidingWindow.shortestRunWithSumAtLeast(values, 50_002)).isEqualTo(3);
        }
    }
}
