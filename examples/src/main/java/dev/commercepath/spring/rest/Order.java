package dev.commercepath.spring.rest;

import java.util.List;

/** A placed order, as the API returns it. */
public record Order(String id, String customerId, List<OrderRequest.Line> lines, long totalPaise) {}
