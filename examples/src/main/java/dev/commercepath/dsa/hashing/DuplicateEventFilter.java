package dev.commercepath.dsa.hashing;

import java.util.LinkedHashMap;
import java.util.Map;

// region filter
/**
 * Drops events that were already processed, such as a second "order placed" message
 * for the same order. Message brokers usually deliver at least once, so the same
 * event can arrive twice, for example after a consumer restarts.
 *
 * <p>Remembers the last {@code capacity} event IDs only, so memory stays bounded. An ID
 * older than that is forgotten and would be accepted again: size the capacity to cover
 * how far apart duplicates can arrive, or keep the IDs in the database instead (see the
 * kafka-patterns lesson). Not thread safe: use one per consumer thread.
 */
public final class DuplicateEventFilter {

    private final Map<String, Boolean> recent;

    public DuplicateEventFilter(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1, was " + capacity);
        }
        this.recent = new LinkedHashMap<>(16, 0.75f, false) {   // insertion order: oldest first
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > capacity;
            }
        };
    }

    /** True the first time an ID is seen (process the event); false for a repeat (skip it). */
    public boolean firstTime(String eventId) {
        return recent.putIfAbsent(eventId, Boolean.TRUE) == null;
    }
}
// endregion filter
