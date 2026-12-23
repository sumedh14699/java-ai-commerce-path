package dev.commercepath.dsa.linkedlist;

import java.util.ArrayList;
import java.util.List;

/**
 * Singly linked list templates. Every node knows only the next node, so each change is a
 * matter of rewiring {@code next} references in the right order without losing the rest
 * of the list.
 */
public final class LinkedLists {

    private LinkedLists() {
    }

    // region node
    public static final class Node {
        final int value;
        Node next;

        Node(int value, Node next) {
            this.value = value;
            this.next = next;
        }
    }
    // endregion node

    /** Builds a list from values, or returns null for none. */
    public static Node of(int... values) {
        Node head = null;
        for (int i = values.length - 1; i >= 0; i--) {
            head = new Node(values[i], head);
        }
        return head;
    }

    /** The values from head to tail. */
    public static List<Integer> toList(Node head) {
        List<Integer> values = new ArrayList<>();
        for (Node n = head; n != null; n = n.next) {
            values.add(n.value);
        }
        return values;
    }

    // region brute-force
    /** O(n) time and O(n) extra space: copy the values out, then build a new list backwards. */
    public static Node reverseByCopy(Node head) {
        List<Integer> values = toList(head);
        Node reversed = null;
        for (int value : values) {
            reversed = new Node(value, reversed);
        }
        return reversed;
    }
    // endregion brute-force

    // region reverse
    /** O(n) time, O(1) extra space: turn each next reference around, in place. */
    public static Node reverse(Node head) {
        Node prev = null;
        Node curr = head;
        while (curr != null) {
            Node next = curr.next;   // 1. remember the rest of the list
            curr.next = prev;        // 2. point this node backwards
            prev = curr;             // 3. move both pointers one step on
            curr = next;
        }
        return prev;                 // the old tail is the new head
    }
    // endregion reverse

    // region middle
    /**
     * O(n) time, O(1) space: fast moves two nodes for each one slow moves, so slow is
     * halfway when fast runs out. With an even count it returns the second middle node.
     */
    public static Node middle(Node head) {
        Node slow = head;
        Node fast = head;
        while (fast != null && fast.next != null) {
            slow = slow.next;
            fast = fast.next.next;
        }
        return slow;
    }
    // endregion middle

    // region cycle
    /** O(n) time, O(1) space: in a loop, the fast pointer eventually laps the slow one. */
    public static boolean hasCycle(Node head) {
        Node slow = head;
        Node fast = head;
        while (fast != null && fast.next != null) {
            slow = slow.next;
            fast = fast.next.next;
            if (slow == fast) {
                return true;
            }
        }
        return false;
    }
    // endregion cycle

    // region merge
    /** O(a + b) time, O(1) extra space: splice the nodes of two sorted lists into one. */
    public static Node mergeSorted(Node a, Node b) {
        Node dummy = new Node(0, null);    // a placeholder before the real head: no special case for the first node
        Node tail = dummy;
        while (a != null && b != null) {
            if (a.value <= b.value) {      // <= takes equal values from a first, so the merge is stable
                tail.next = a;
                a = a.next;
            } else {
                tail.next = b;
                b = b.next;
            }
            tail = tail.next;
        }
        tail.next = (a != null) ? a : b;   // one list is used up: attach the rest of the other
        return dummy.next;
    }
    // endregion merge
}
