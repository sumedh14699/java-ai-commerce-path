package dev.commercepath.design.method;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the "Where is my order?" page shows for one order. Couriers resend updates and deliver them out of order,
 * so the timeline ignores repeats by event id and orders by when things happened, not when the update arrived.
 * In the service this is a table with a unique key on event_id and a query ordered by happened_at; the rules are
 * the same.
 */
public final class TrackingTimeline {

    private static final Comparator<TrackingEvent> BY_TIME =
            Comparator.comparing(TrackingEvent::happenedAt).thenComparing(TrackingEvent::eventId);

    private final Map<String, TrackingEvent> byEventId = new HashMap<>();

    // region apply
    /** Returns false when the update was already recorded, so the caller can skip any side effects. */
    public boolean apply(TrackingEvent event) {
        return byEventId.putIfAbsent(event.eventId(), event) == null;
    }

    /** The current status: the update that happened last, whenever it arrived. */
    public Optional<TrackingEvent> latest() {
        return byEventId.values().stream().max(BY_TIME);
    }
    // endregion apply

    public List<TrackingEvent> history() {
        return byEventId.values().stream().sorted(BY_TIME).toList();
    }
}
