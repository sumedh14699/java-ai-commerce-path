package dev.commercepath.dsa.heap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/heap.test.ts. */
class MinHeapTest {

    @Test
    void addsAndPollsInAscendingOrder() {
        MinHeap heap = new MinHeap();
        for (int v : new int[] {20, 8, 15, 3, 11, 9}) {
            heap.add(v);
        }
        assertThat(heap.toArray()).containsExactly(3, 8, 9, 20, 11, 15);
        assertThat(heap.peek()).isEqualTo(3);
        List<Integer> polled = new ArrayList<>();
        while (!heap.isEmpty()) {
            polled.add(heap.poll());
        }
        assertThat(polled).containsExactly(3, 8, 9, 11, 15, 20);
    }

    @Test
    void handlesEmptyOneAndDuplicates() {
        MinHeap empty = new MinHeap();
        assertThatThrownBy(empty::peek).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(empty::poll).isInstanceOf(NoSuchElementException.class);
        assertThat(MinHeap.of().isEmpty()).isTrue();

        MinHeap one = MinHeap.of(7);
        assertThat(one.poll()).isEqualTo(7);
        assertThat(one.isEmpty()).isTrue();

        MinHeap dupes = MinHeap.of(5, 5, 1, 5, 1);
        List<Integer> polled = new ArrayList<>();
        while (!dupes.isEmpty()) {
            polled.add(dupes.poll());
        }
        assertThat(polled).containsExactly(1, 1, 5, 5, 5);
    }

    @Test
    void heapifyBuildsAValidHeapBottomUp() {
        assertThat(MinHeap.of(20, 8, 15, 3, 11, 9).toArray()).containsExactly(3, 8, 9, 20, 11, 15);
        assertThat(MinHeap.of(9, 8, 7, 6, 5, 4, 3, 2, 1).toArray()).containsExactly(1, 2, 3, 6, 5, 4, 7, 8, 9);
    }

    @Test
    void matchesPriorityQueueOnRandomOperations() {
        Random random = new Random(17);
        MinHeap heap = new MinHeap();
        PriorityQueue<Integer> reference = new PriorityQueue<>();
        for (int op = 0; op < 100_000; op++) {
            if (reference.isEmpty() || random.nextInt(3) > 0) {
                int v = random.nextInt(1_000) - 500;
                heap.add(v);
                reference.add(v);
            } else {
                assertThat(heap.poll()).isEqualTo(reference.poll());
            }
            assertThat(heap.size()).isEqualTo(reference.size());
            if (!reference.isEmpty()) {
                assertThat(heap.peek()).isEqualTo(reference.peek());
            }
        }
        assertThat(isHeap(heap.toArray())).isTrue();
    }

    @Test
    void sortsAMillionValues() {
        Random random = new Random(23);
        int[] values = random.ints(1_000_000).toArray();
        MinHeap heap = MinHeap.of(values);
        assertThat(isHeap(heap.toArray())).isTrue();
        int previous = Integer.MIN_VALUE;
        while (!heap.isEmpty()) {
            int v = heap.poll();
            assertThat(v).isGreaterThanOrEqualTo(previous);
            previous = v;
        }
    }

    private static boolean isHeap(int[] a) {
        for (int i = 1; i < a.length; i++) {
            if (a[(i - 1) / 2] > a[i]) {
                return false;
            }
        }
        return true;
    }
}
