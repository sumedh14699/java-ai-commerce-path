package dev.commercepath.design.method;

import java.time.Instant;

/** One update from a courier, such as "out for delivery". The courier gives each update its own id. */
public record TrackingEvent(String eventId, String orderId, String status, Instant happenedAt) {}
