package dev.commercepath.dsa.backtracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/backtracking.test.ts. */
class BacktrackingTest {

    @Test
    void listsSubsetsInTakeThenSkipOrder() {
        assertThat(Backtracking.subsets(new int[] {1, 2, 3})).containsExactly(
            List.of(1, 2, 3), List.of(1, 2), List.of(1, 3), List.of(1),
            List.of(2, 3), List.of(2), List.of(3), List.of());
        assertThat(Backtracking.subsetsByBitmask(new int[] {1, 2, 3}))
            .containsExactlyInAnyOrderElementsOf(Backtracking.subsets(new int[] {1, 2, 3}));
    }

    @Test
    void handlesEmptyOneAndDuplicateValues() {
        assertThat(Backtracking.subsets(new int[] {})).containsExactly(List.of());
        assertThat(Backtracking.subsets(new int[] {5})).containsExactly(List.of(5), List.of());
        assertThat(Backtracking.subsets(new int[] {2, 2})).hasSize(4);   // positions differ, values repeat
        assertThat(Backtracking.permutations(new int[] {})).containsExactly(List.of());
        assertThat(Backtracking.permutations(new int[] {7})).containsExactly(List.of(7));
        assertThat(Backtracking.combinationSum(new int[] {3, 3, 5}, 8)).containsExactly(List.of(3, 5));
        assertThat(Backtracking.combinationSum(new int[] {4}, 0)).containsExactly(List.of());
        assertThat(Backtracking.combinationSum(new int[] {}, 5)).isEmpty();
    }

    @Test
    void listsPermutationsInOrder() {
        assertThat(Backtracking.permutations(new int[] {1, 2, 3})).containsExactly(
            List.of(1, 2, 3), List.of(1, 3, 2), List.of(2, 1, 3), List.of(2, 3, 1), List.of(3, 1, 2), List.of(3, 2, 1));
        // A HashSet keeps this check linear; comparing every pair of 40,320 lists would take minutes.
        assertThat(new HashSet<>(Backtracking.permutations(new int[] {1, 2, 3, 4, 5, 6, 7, 8}))).hasSize(40_320);
    }

    @Test
    void findsCombinationsThatReuseCandidates() {
        assertThat(Backtracking.combinationSum(new int[] {5, 3, 4}, 8)).containsExactly(List.of(3, 5), List.of(4, 4));
        assertThat(Backtracking.combinationSum(new int[] {4, 6}, 3)).isEmpty();
    }

    @Test
    void rejectsCandidatesThatNeverShrinkTheTarget() {
        // A 0 could be added forever without changing what is left.
        assertThatIllegalArgumentException().isThrownBy(() -> Backtracking.combinationSum(new int[] {0, 2}, 4));
        assertThatIllegalArgumentException().isThrownBy(() -> Backtracking.combinationSum(new int[] {-1, 3}, 2));
    }

    @Test
    void combinationSumAgreesWithCountingEveryMix() {
        Random random = new Random(61);
        for (int round = 0; round < 300; round++) {
            int[] candidates = random.ints(1 + random.nextInt(4), 1, 9).distinct().toArray();
            int target = random.nextInt(20);
            List<List<Integer>> expected = new ArrayList<>();
            countEveryMix(candidates.clone(), target, expected);
            assertThat(Backtracking.combinationSum(candidates, target)).containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    @Test
    void countsQueenPlacements() {
        int[] known = {1, 1, 0, 0, 2, 10, 4, 40, 92, 352, 724};   // n = 0 to 10
        for (int n = 0; n < known.length; n++) {
            assertThat(Backtracking.countQueens(n)).as("n = %d", n).isEqualTo(known[n]);
        }
    }

    @Test
    void sixteenValuesGiveEverySubsetOnce() {
        int[] values = IntStream.range(0, 16).toArray();
        List<List<Integer>> all = Backtracking.subsets(values);
        Set<List<Integer>> distinct = new HashSet<>(all);
        assertThat(all).hasSize(1 << 16);
        assertThat(distinct).hasSize(1 << 16).isEqualTo(new HashSet<>(Backtracking.subsetsByBitmask(values)));
    }

    /** A plain reference: try every count of every candidate, with no pruning and no early stop. */
    private static void countEveryMix(int[] candidates, int target, List<List<Integer>> out) {
        java.util.Arrays.sort(candidates);
        mix(candidates, 0, target, new ArrayList<>(), out);
    }

    private static void mix(int[] c, int i, int remaining, List<Integer> path, List<List<Integer>> out) {
        if (i == c.length) {
            if (remaining == 0) {
                out.add(List.copyOf(path));
            }
            return;
        }
        for (int count = 0; count * c[i] <= remaining; count++) {
            for (int k = 0; k < count; k++) {
                path.add(c[i]);
            }
            mix(c, i + 1, remaining - count * c[i], path, out);
            for (int k = 0; k < count; k++) {
                path.remove(path.size() - 1);
            }
        }
    }
}
