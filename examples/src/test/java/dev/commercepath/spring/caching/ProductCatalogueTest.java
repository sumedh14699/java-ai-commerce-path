package dev.commercepath.spring.caching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** The catalogue's caching rules, checked with Spring's in-memory cache. RedisCacheTest repeats them on Redis. */
class ProductCatalogueTest {

    CountingSource source = new CountingSource();
    AnnotationConfigApplicationContext context;
    ProductCatalogue catalogue;

    @BeforeEach
    void start() {
        context = TestCaches.start(new ConcurrentMapCacheManager("products"), source);
        catalogue = context.getBean(ProductCatalogue.class);
    }

    @AfterEach
    void stop() {
        context.close();
    }

    // region read-test
    @Test
    void theSecondReadComesFromTheCache() {
        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);

        assertThat(source.loads()).isEqualTo(1);
    }

    @Test
    void eachSkuHasItsOwnEntry() {
        catalogue.product("RUN-9");
        catalogue.product("SOX-1");

        assertThat(source.loads()).isEqualTo(2);
    }
    // endregion read-test

    // region write-test
    @Test
    void changingThePriceEvictsSoTheNextReadIsFresh() {
        catalogue.product("RUN-9");

        catalogue.changePrice("RUN-9", 2_999_00);

        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(2_999_00);
        assertThat(source.loads()).isEqualTo(2);
    }
    // endregion write-test

    // region unknown-test
    /** Nothing is stored for a SKU that does not exist, so every lookup reaches the database. */
    @Test
    void unknownSkusAreNotCached() {
        assertThatThrownBy(() -> catalogue.product("NOPE-1")).isInstanceOf(ProductCatalogue.UnknownProductException.class);
        assertThatThrownBy(() -> catalogue.product("NOPE-1")).isInstanceOf(ProductCatalogue.UnknownProductException.class);

        assertThat(source.loads()).isEqualTo(2);
    }
    // endregion unknown-test

    // region sync-test
    /** ConcurrentMapCache loads a missing key with computeIfAbsent, so sync = true means one load. */
    @Test
    void withSyncSixteenCallersOnAColdKeyCauseOneLoad() throws Exception {
        source.holdReadsUntil(16);

        TestCaches.together(TestCaches.times(16, () -> catalogue.product("RUN-9")));

        assertThat(source.loads()).isEqualTo(1);
    }
    // endregion sync-test
}
