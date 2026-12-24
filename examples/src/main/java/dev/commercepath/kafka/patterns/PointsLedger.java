package dev.commercepath.kafka.patterns;

/** Awards loyalty points for an order. */
public interface PointsLedger {

    /** Returns false when this event was already handled, so nothing changed. */
    boolean award(String eventId, OrderPlaced event);
}
