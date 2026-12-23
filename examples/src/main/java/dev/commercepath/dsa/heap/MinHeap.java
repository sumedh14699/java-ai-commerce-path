package dev.commercepath.dsa.heap;

import java.util.Arrays;
import java.util.NoSuchElementException;

/**
 * A binary min-heap of ints, stored in an array. The children of index i are at 2i + 1 and
 * 2i + 2, and its parent is at (i - 1) / 2. Every parent is at most each of its children, so
 * the smallest value is always at index 0. It sifts the same way as java.util.PriorityQueue.
 */
public final class MinHeap {

    // region fields
    private int[] heap = new int[8];
    private int size;
    // endregion fields

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int peek() {
        if (size == 0) {
            throw new NoSuchElementException("The heap is empty");
        }
        return heap[0];
    }

    // region add
    public void add(int value) {
        if (size == heap.length) {
            heap = Arrays.copyOf(heap, size * 2);
        }
        heap[size] = value;                         // the next free slot keeps the tree complete
        siftUp(size++);
    }

    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (heap[parent] <= heap[i]) {
                return;                             // in order: stop
            }
            swap(i, parent);
            i = parent;
        }
    }
    // endregion add

    // region poll
    public int poll() {
        int min = peek();
        heap[0] = heap[--size];                     // the last value fills the hole at the root
        siftDown(0);
        return min;
    }

    private void siftDown(int i) {
        while (true) {
            int left = 2 * i + 1;
            if (left >= size) {
                return;                             // a leaf: no children
            }
            int right = left + 1;
            int child = right < size && heap[right] < heap[left] ? right : left;   // the smaller child
            if (heap[i] <= heap[child]) {
                return;
            }
            swap(i, child);
            i = child;
        }
    }
    // endregion poll

    // region heapify
    /** Builds a heap from all the values at once, in O(n): sift down every parent, the last one first. */
    public static MinHeap of(int... values) {
        MinHeap h = new MinHeap();
        h.heap = Arrays.copyOf(values, Math.max(8, values.length));
        h.size = values.length;
        for (int i = h.size / 2 - 1; i >= 0; i--) {
            h.siftDown(i);
        }
        return h;
    }
    // endregion heapify

    /** The backing array up to size, for tests and the visualizer comparison. */
    int[] toArray() {
        return Arrays.copyOf(heap, size);
    }

    private void swap(int a, int b) {
        int t = heap[a];
        heap[a] = heap[b];
        heap[b] = t;
    }
}
