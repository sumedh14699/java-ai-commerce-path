package dev.commercepath.data.jpa;

/** One row of a report: an order and its total, with no entities involved. */
public record OrderTotal(Long orderId, Long totalPaise) {}
