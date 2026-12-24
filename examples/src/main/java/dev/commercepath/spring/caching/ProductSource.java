package dev.commercepath.spring.caching;

import java.util.Optional;

/** The database behind the cache. */
public interface ProductSource {

    Optional<Product> find(String sku);

    void changePrice(String sku, long pricePaise);
}
