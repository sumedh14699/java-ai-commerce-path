package dev.commercepath.java.collections;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// region recently-viewed
/**
 * The last few products a shopper looked at, newest first, with no duplicates.
 *
 * <p>A LinkedHashMap in access order moves an entry to the end every time it is read or
 * written, and removeEldestEntry drops the least recently used entry once the map is full.
 * That makes it a small LRU cache. Not thread safe: keep one per session.
 */
public final class RecentlyViewed {

    private final int capacity;
    private final LinkedHashMap<Sku, Boolean> views;

    public RecentlyViewed(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.capacity = capacity;
        this.views = new LinkedHashMap<>(16, 0.75f, true) {  // true = access order
            @Override
            protected boolean removeEldestEntry(Map.Entry<Sku, Boolean> eldest) {
                return size() > RecentlyViewed.this.capacity;
            }
        };
    }

    public void view(Sku sku) {
        views.put(sku, Boolean.TRUE);  // a repeat view moves the SKU to the newest end
    }

    /** Newest first. sequencedKeySet() and reversed() are new in Java 21. */
    public List<Sku> newestFirst() {
        return List.copyOf(views.sequencedKeySet().reversed());
    }
}
// endregion recently-viewed
