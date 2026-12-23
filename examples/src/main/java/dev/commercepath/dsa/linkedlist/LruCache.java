package dev.commercepath.dsa.linkedlist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A least-recently-used cache built by hand: a {@link HashMap} finds an entry in O(1), and
 * a doubly linked list keeps entries in order of use, so moving or removing one is also
 * O(1). {@code java.util.LinkedHashMap} with access order does the same job; this class
 * shows how. Not thread-safe.
 */
public final class LruCache<K, V> {

    // region fields
    private static final class Entry<K, V> {
        final K key;
        V value;
        Entry<K, V> prev;
        Entry<K, V> next;

        Entry(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private final int capacity;
    private final Map<K, Entry<K, V>> index = new HashMap<>();
    // Sentinels: head.next is the least recently used entry, tail.prev the most recent.
    // With them, insert and unlink never need to check for null neighbours.
    private final Entry<K, V> head = new Entry<>(null, null);
    private final Entry<K, V> tail = new Entry<>(null, null);
    // endregion fields

    public LruCache(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1: " + capacity);
        }
        this.capacity = capacity;
        head.next = tail;
        tail.prev = head;
    }

    // region operations
    /** O(1): the value, and marks the key as just used. */
    public Optional<V> get(K key) {
        Entry<K, V> entry = index.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        unlink(entry);
        insertBeforeTail(entry);
        return Optional.of(entry.value);
    }

    /** O(1): stores the value as the most recent entry, evicting the least recent if full. */
    public void put(K key, V value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        Entry<K, V> entry = index.get(key);
        if (entry != null) {
            entry.value = value;
            unlink(entry);
            insertBeforeTail(entry);
            return;
        }
        if (index.size() == capacity) {
            Entry<K, V> eldest = head.next;
            unlink(eldest);
            index.remove(eldest.key);
        }
        entry = new Entry<>(key, value);
        insertBeforeTail(entry);
        index.put(key, entry);
    }

    private void unlink(Entry<K, V> entry) {
        entry.prev.next = entry.next;
        entry.next.prev = entry.prev;
    }

    private void insertBeforeTail(Entry<K, V> entry) {
        entry.prev = tail.prev;
        entry.next = tail;
        tail.prev.next = entry;
        tail.prev = entry;
    }
    // endregion operations

    public int size() {
        return index.size();
    }

    /** Keys from least to most recently used. */
    public List<K> keysOldestFirst() {
        List<K> keys = new ArrayList<>();
        for (Entry<K, V> e = head.next; e != tail; e = e.next) {
            keys.add(e.key);
        }
        return keys;
    }
}
