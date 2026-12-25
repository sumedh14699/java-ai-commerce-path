package dev.commercepath.dsa.twopointers;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.dsa.twopointers.TwoPointers.Bounds;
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

    /** The second worked problem. It has no visualizer. */
    @Nested
    class ThreeWayPartition {

        /** Checks the three groups, and that no value was lost or added. */
        private void assertPartitioned(int[] before, int[] after, int pivot, Bounds bounds) {
            int firstWrong = -1;   // one assertion, not one per value: the large test has a million
            for (int i = 0; i < after.length && firstWrong < 0; i++) {
                boolean right = i < bounds.equalStart() ? after[i] < pivot
                        : i < bounds.greaterStart() ? after[i] == pivot
                        : after[i] > pivot;
                if (!right) {
                    firstWrong = i;
                }
            }
            assertThat(firstWrong).as("first index in the wrong group").isEqualTo(-1);
            int[] sortedBefore = before.clone();
            int[] sortedAfter = after.clone();
            Arrays.sort(sortedBefore);
            Arrays.sort(sortedAfter);
            assertThat(Arrays.equals(sortedAfter, sortedBefore)).as("same values as before").isTrue();
        }

        private Bounds partitionAndCheck(int[] values, int pivot) {
            int[] before = values.clone();
            Bounds bounds = TwoPointers.partitionThreeWay(values, pivot);
            assertPartitioned(before, values, pivot, bounds);
            return bounds;
        }

        @Test
        void makesThreeGroups() {
            int[] values = {2, 0, 2, 1, 1, 0};
            assertThat(partitionAndCheck(values, 1)).isEqualTo(new Bounds(2, 4));
            assertThat(values).containsExactly(0, 0, 1, 1, 2, 2);
        }

        @Test
        void handlesEmptyAndOne() {
            assertThat(partitionAndCheck(new int[] {}, 5)).isEqualTo(new Bounds(0, 0));
            assertThat(partitionAndCheck(new int[] {3}, 5)).isEqualTo(new Bounds(1, 1));
            assertThat(partitionAndCheck(new int[] {5}, 5)).isEqualTo(new Bounds(0, 1));
            assertThat(partitionAndCheck(new int[] {9}, 5)).isEqualTo(new Bounds(0, 0));
        }

        @Test
        void handlesDuplicatesAndAPivotThatIsNotPresent() {
            assertThat(partitionAndCheck(new int[] {4, 4, 4, 4}, 4)).isEqualTo(new Bounds(0, 4));
            assertThat(partitionAndCheck(new int[] {7, 1, 7, 1, 7}, 4)).isEqualTo(new Bounds(2, 2));
        }

        @Test
        void handlesTheExtremeIntValues() {
            int[] values = {Integer.MAX_VALUE, 0, Integer.MIN_VALUE, Integer.MAX_VALUE};
            assertThat(partitionAndCheck(values, Integer.MAX_VALUE)).isEqualTo(new Bounds(2, 4));
            assertThat(partitionAndCheck(values.clone(), Integer.MIN_VALUE)).isEqualTo(new Bounds(0, 1));
        }

        @Test
        void agreesWithCountingOnRandomInput() {
            Random random = new Random(21);
            for (int trial = 0; trial < 2_000; trial++) {
                int[] values = random.ints(random.nextInt(15), -5, 6).toArray();
                int pivot = random.nextInt(13) - 6;
                int below = (int) Arrays.stream(values).filter(v -> v < pivot).count();
                int equal = (int) Arrays.stream(values).filter(v -> v == pivot).count();
                assertThat(partitionAndCheck(values, pivot)).isEqualTo(new Bounds(below, below + equal));
            }
        }

        @Test
        void handlesALargeInput() {
            int[] values = new Random(5).ints(1_000_000, 0, 3).toArray();
            int below = (int) Arrays.stream(values).filter(v -> v == 0).count();
            int equal = (int) Arrays.stream(values).filter(v -> v == 1).count();
            assertThat(partitionAndCheck(values, 1)).isEqualTo(new Bounds(below, below + equal));
        }
    }
}
