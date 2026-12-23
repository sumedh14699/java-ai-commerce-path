package dev.commercepath.dsa.twopointers;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.dsa.twopointers.TwoPointers.Pair;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/two-pointers.test.ts. */
class TwoPointersTest {

    @Nested
    class PairWithSum {

        @Test
        void findsThePair() {
            assertThat(TwoPointers.pairWithSum(new int[] {1, 3, 4, 6, 8, 11}, 10)).contains(new Pair(2, 3));  // 4 + 6
        }

        @Test
        void handlesEmptyOneAndNoAnswer() {
            assertThat(TwoPointers.pairWithSum(new int[] {}, 5)).isEmpty();
            assertThat(TwoPointers.pairWithSum(new int[] {5}, 10)).isEmpty();
            assertThat(TwoPointers.pairWithSum(new int[] {1, 2, 3}, 100)).isEmpty();
        }

        @Test
        void handlesDuplicatesAndNegatives() {
            assertThat(TwoPointers.pairWithSum(new int[] {2, 2, 2}, 4)).contains(new Pair(0, 2));
            assertThat(TwoPointers.pairWithSum(new int[] {-5, -2, 0, 3, 7}, 1)).contains(new Pair(1, 3));
        }

        @Test
        void doesNotOverflow() {
            int[] values = {Integer.MIN_VALUE, 0, Integer.MAX_VALUE};
            assertThat(TwoPointers.pairWithSum(values, -1)).contains(new Pair(0, 2));
            assertThat(TwoPointers.pairWithSum(new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE}, 2L * Integer.MAX_VALUE))
                    .contains(new Pair(0, 1));
        }

        @Test
        void agreesWithBruteForceOnRandomSortedInput() {
            Random random = new Random(9);
            for (int trial = 0; trial < 2_000; trial++) {
                int[] values = random.ints(random.nextInt(12), -20, 21).sorted().toArray();
                int target = random.nextInt(41) - 20;
                Optional<Pair> fast = TwoPointers.pairWithSum(values, target);
                assertThat(fast.isPresent()).isEqualTo(TwoPointers.pairWithSumBruteForce(values, target).isPresent());
                fast.ifPresent(p -> assertThat((long) values[p.left()] + values[p.right()]).isEqualTo(target));
            }
        }

        @Test
        void handlesALargeInput() {
            int[] values = new int[1_000_000];
            Arrays.setAll(values, i -> i);
            assertThat(TwoPointers.pairWithSum(values, 1_999_997)).contains(new Pair(999_998, 999_999));
        }
    }

    @Nested
    class RemoveDuplicates {

        @Test
        void keepsOneOfEach() {
            int[] values = {1, 1, 2, 3, 3, 3, 7};
            int count = TwoPointers.removeDuplicates(values);
            assertThat(count).isEqualTo(4);
            assertThat(Arrays.copyOf(values, count)).containsExactly(1, 2, 3, 7);
        }

        @Test
        void handlesEmptyOneAndAllTheSame() {
            assertThat(TwoPointers.removeDuplicates(new int[] {})).isZero();
            assertThat(TwoPointers.removeDuplicates(new int[] {4})).isEqualTo(1);
            int[] same = {9, 9, 9, 9};
            assertThat(TwoPointers.removeDuplicates(same)).isEqualTo(1);
            assertThat(same[0]).isEqualTo(9);
        }

        @Test
        void agreesWithDistinctOnRandomInput() {
            Random random = new Random(4);
            for (int trial = 0; trial < 1_000; trial++) {
                int[] values = random.ints(random.nextInt(20), 0, 8).sorted().toArray();
                int[] expected = Arrays.stream(values).distinct().toArray();
                int count = TwoPointers.removeDuplicates(values);
                assertThat(Arrays.copyOf(values, count)).containsExactly(expected);
            }
        }
    }
}
