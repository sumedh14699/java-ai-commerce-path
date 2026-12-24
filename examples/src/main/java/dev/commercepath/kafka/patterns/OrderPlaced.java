package dev.commercepath.kafka.patterns;

/** The event the order service publishes, as JSON, when an order is saved. */
public record OrderPlaced(String orderId, String customerId, long totalPaise) {}
