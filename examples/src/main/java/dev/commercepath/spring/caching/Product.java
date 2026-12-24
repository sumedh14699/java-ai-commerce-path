package dev.commercepath.spring.caching;

/** A product as the catalogue serves it, and as it is stored in the cache. */
public record Product(String sku, String name, long pricePaise) {}
