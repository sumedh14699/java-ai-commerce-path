package dev.commercepath.spring.rest;

import java.util.Optional;

/** Where products and their prices come from. */
public interface Catalogue {

    Optional<Product> find(String sku);

    record Product(String sku, String name, long pricePaise) {}
}
