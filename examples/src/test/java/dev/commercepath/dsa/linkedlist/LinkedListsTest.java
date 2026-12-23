package dev.commercepath.dsa.linkedlist;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.dsa.linkedlist.LinkedLists.Node;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/linked-list.test.ts. */
class LinkedListsTest {

    @Test
    void reversesInPlace() {
        Node head = LinkedLists.of(1, 2, 3, 4, 5);
        Node oldHead = head;
        Node reversed = LinkedLists.reverse(head);
        assertThat(LinkedLists.toList(reversed)).containsExactly(5, 4, 3, 2, 1);
        assertThat(oldHead.next).isNull();   // the old head is now the tail
    }

    @Test
    void reversesEmptyOneAndDuplicates() {
        assertThat(LinkedLists.reverse(null)).isNull();
        assertThat(LinkedLists.toList(LinkedLists.reverse(LinkedLists.of(7)))).containsExactly(7);
        assertThat(LinkedLists.toList(LinkedLists.reverse(LinkedLists.of(2, 2, 1)))).containsExactly(1, 2, 2);
    }

    @Test
    void agreesWithTheCopyingVersion() {
        for (int n = 0; n < 30; n++) {
            int[] values = IntStream.range(0, n).map(i -> (i * 7) % 5).toArray();
            assertThat(LinkedLists.toList(LinkedLists.reverse(LinkedLists.of(values))))
                    .isEqualTo(LinkedLists.toList(LinkedLists.reverseByCopy(LinkedLists.of(values))));
        }
    }

    @Test
    void reversesALongListWithoutRecursion() {
        int[] values = IntStream.range(0, 1_000_000).toArray();
        Node reversed = LinkedLists.reverse(LinkedLists.of(values));
        assertThat(reversed.value).isEqualTo(999_999);
    }

    @Test
    void findsTheMiddle() {
        assertThat(LinkedLists.middle(LinkedLists.of(1, 2, 3, 4, 5)).value).isEqualTo(3);
        assertThat(LinkedLists.middle(LinkedLists.of(1, 2, 3, 4)).value).isEqualTo(3);  // the second middle
        assertThat(LinkedLists.middle(LinkedLists.of(9)).value).isEqualTo(9);
        assertThat(LinkedLists.middle(null)).isNull();
    }

    @Test
    void mergesTwoSortedLists() {
        assertThat(LinkedLists.toList(LinkedLists.mergeSorted(LinkedLists.of(1, 3, 5), LinkedLists.of(2, 3, 4))))
                .containsExactly(1, 2, 3, 3, 4, 5);
        assertThat(LinkedLists.mergeSorted(null, null)).isNull();
        assertThat(LinkedLists.toList(LinkedLists.mergeSorted(LinkedLists.of(1), null))).containsExactly(1);
        assertThat(LinkedLists.toList(LinkedLists.mergeSorted(null, LinkedLists.of(2, 2)))).containsExactly(2, 2);
    }

    @Test
    void mergeIsStableAndAgreesWithSorting() {
        Node a = LinkedLists.of(1, 2);
        Node b = LinkedLists.of(1);
        assertThat(LinkedLists.mergeSorted(a, b)).isSameAs(a);   // on a tie, the node from the first list comes first
        Random random = new Random(7);
        for (int trial = 0; trial < 500; trial++) {
            int[] x = random.ints(random.nextInt(10), 0, 10).sorted().toArray();
            int[] y = random.ints(random.nextInt(10), 0, 10).sorted().toArray();
            List<Integer> expected = new ArrayList<>(IntStream.concat(IntStream.of(x), IntStream.of(y)).boxed().toList());
            expected.sort(null);
            assertThat(LinkedLists.toList(LinkedLists.mergeSorted(LinkedLists.of(x), LinkedLists.of(y)))).isEqualTo(expected);
        }
    }

    @Test
    void detectsACycle() {
        Node head = LinkedLists.of(1, 2, 3, 4);
        assertThat(LinkedLists.hasCycle(head)).isFalse();
        head.next.next.next.next = head.next;   // 4 -> 2
        assertThat(LinkedLists.hasCycle(head)).isTrue();
        Node single = LinkedLists.of(1);
        single.next = single;
        assertThat(LinkedLists.hasCycle(single)).isTrue();
        assertThat(LinkedLists.hasCycle(null)).isFalse();
    }
}
