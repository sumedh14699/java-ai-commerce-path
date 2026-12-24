package dev.commercepath.spring.caching;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;

/** Reads products through the cache. The cache is never the source of truth: the database is. */
public class ProductCatalogue {

    private final ProductSource source;

    public ProductCatalogue(ProductSource source) {
        this.source = source;
    }

    // region read
    /**
     * Cache-aside: look in the cache first. On a miss, load from the database and store the result. With
     * sync = true, Spring asks the cache to let one caller load a missing key while the others wait; whether
     * the cache can do that is up to the cache.
     */
    @Cacheable(cacheNames = "products", key = "#sku", sync = true)
    public Product product(String sku) {
        return source.find(sku).orElseThrow(() -> new UnknownProductException(sku));
    }
    // endregion read

    // region write
    /** Evict rather than put: the next read loads the row as committed, so two writers cannot race in the cache. */
    @CacheEvict(cacheNames = "products", key = "#sku")
    public void changePrice(String sku, long pricePaise) {
        source.changePrice(sku, pricePaise);
    }
    // endregion write

    /** Thrown for a SKU the database does not have. Exceptions are never cached. */
    public static final class UnknownProductException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        UnknownProductException(String sku) {
            super("No product " + sku);
        }
    }
}
