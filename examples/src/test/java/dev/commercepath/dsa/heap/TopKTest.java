package dev.commercepath.dsa.heap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.heap.TopK.RunningMedian;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TopKTest {

    @Test
    void keepsTheLargestK() {
        int[] values = {12, 40, 7, 33, 40, 18, 5, 29};
        assertThat(TopK.largest(values, 3)).containsExactly(40, 40, 33);
        assertThat(TopK.largestBySorting(values, 3)).containsExactly(40, 40, 33);
    }

    @Test
    void handlesEdgeSizes() {
        assertThat(TopK.largest(new int[] {}, 3)).isEmpty();
        assertThat(TopK.largest(new int[] {4}, 1)).containsExactly(4);
        assertThat(TopK.largest(new int[] {4, 9}, 0)).isEmpty();
        assertThat(TopK.largest(new int[] {4, 9}, 5)).containsExactly(9, 4);
        assertThat(TopK.largest(new int[] {2, 2, 2}, 2)).containsExactly(2, 2);
        assertThatThrownBy(() -> TopK.largest(new int[] {1}, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void agreesWithSortingOnRandomInput() {
        Random random = new Random(29);
        for (int round = 0; round < 2_000; round++) {
            int[] values = random.ints(random.nextInt(40), -20, 20).toArray();
            int k = random.nextInt(45);
            assertThat(TopK.largest(values, k)).isEqualTo(TopK.largestBySorting(values, k));
        }
        int[] big = random.ints(1_000_000).toArray();
        assertThat(TopK.largest(big, 100)).isEqualTo(TopK.largestBySorting(big, 100));
    }

    @Test
    void tracksTheRunningMedian() {
        RunningMedian median = new RunningMedian();
        assertThatThrownBy(median::median).isInstanceOf(IllegalStateException.class);
        median.add(5);
        assertThat(median.median()).isEqualTo(5.0);
        median.add(15);
        assertThat(median.median()).isEqualTo(10.0);
        median.add(1);
        assertThat(median.median()).isEqualTo(5.0);
        median.add(3);
        assertThat(median.median()).isEqualTo(4.0);
    }

    @Test
    void runningMedianAgreesWithSortingAndDoesNotOverflow() {
        Random random = new Random(31);
        RunningMedian median = new RunningMedian();
        List<Integer> seen = new ArrayList<>();
        for (int i = 0; i < 2_000; i++) {
            int v = random.nextInt(100);                    // many duplicates
            median.add(v);
            seen.add(v);
            List<Integer> sorted = new ArrayList<>(seen);
            Collections.sort(sorted);
            int n = sorted.size();
            double expected = n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
            assertThat(median.median()).isEqualTo(expected);
        }
        RunningMedian big = new RunningMedian();
        big.add(Integer.MAX_VALUE);
        big.add(Integer.MAX_VALUE);
        assertThat(big.median()).isEqualTo((double) Integer.MAX_VALUE);
    }
}
