package dev.commercepath.spring.caching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

class CachePitfallsTest {

    // region collision
    /** Two methods share a cache name, and both take just a SKU, so they share keys too. */
    static class SharedNames {

        @Cacheable("products")
        public Product product(String sku) {
            return new Product(sku, "Trail runner", 3_499_00);
        }

        @Cacheable("products")
        public Integer stock(String sku) {
            return 12;
        }
    }

    @Test
    void twoMethodsSharingACacheReadEachOthersEntries() {
        try (AnnotationConfigApplicationContext context = TestCaches.start(
                new ConcurrentMapCacheManager(), new CountingSource(), SharedNames.class)) {
            SharedNames shop = context.getBean(SharedNames.class);

            shop.product("RUN-9");

            assertThatThrownBy(() -> shop.stock("RUN-9")).isInstanceOf(ClassCastException.class);
        }
    }
    // endregion collision

    /** The catalogue's read, but without sync = true. */
    static class PlainReader {

        private final ProductSource source;

        PlainReader(ProductSource source) {
            this.source = source;
        }

        @Cacheable(cacheNames = "products", key = "#sku")
        public Product product(String sku) {
            return source.find(sku).orElseThrow();
        }
    }

    // region no-sync
    @Test
    void withoutSyncEveryCallerThatMissesLoads() throws Exception {
        CountingSource source = new CountingSource();
        try (AnnotationConfigApplicationContext context = TestCaches.start(
                new ConcurrentMapCacheManager("products"), source, PlainReader.class)) {
            PlainReader reader = context.getBean(PlainReader.class);
            source.holdReadsUntil(16);

            TestCaches.together(TestCaches.times(16, () -> reader.product("RUN-9")));

            assertThat(source.loads()).isEqualTo(16);
        }
    }
    // endregion no-sync

    // region stale-put
    /**
     * A reader loads the old row; the price changes and the entry is evicted; then the reader stores what it
     * loaded. The cache now holds the old price, and only the entry's TTL will remove it.
     */
    @Test
    void aSlowReaderCanStoreTheOldPriceAfterTheEviction() throws Exception {
        CountingSource source = new CountingSource();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (AnnotationConfigApplicationContext context = TestCaches.start(
                new ConcurrentMapCacheManager("products"), source, PlainReader.class)) {
            PlainReader reader = context.getBean(PlainReader.class);
            ProductCatalogue catalogue = context.getBean(ProductCatalogue.class);
            CountDownLatch read = new CountDownLatch(1);
            CountDownLatch changed = new CountDownLatch(1);
            source.afterEachRead(() -> {
                read.countDown();
                CountingSource.await(changed, 5);
            });

            Future<Product> slow = pool.submit(() -> reader.product("RUN-9"));
            assertThat(read.await(5, TimeUnit.SECONDS)).isTrue();
            source.afterEachRead(() -> {});
            catalogue.changePrice("RUN-9", 2_999_00);   // the row changes; there is no entry yet to evict
            changed.countDown();
            slow.get(5, TimeUnit.SECONDS);              // the reader stores the price it read before the change

            assertThat(source.find("RUN-9").orElseThrow().pricePaise()).isEqualTo(2_999_00);
            assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
        } finally {
            pool.shutdownNow();
        }
    }
    // endregion stale-put

    // region before-commit
    /** A cache that writes down each eviction. */
    static final class RecordingCache extends ConcurrentMapCache {

        private final List<String> events;

        RecordingCache(String name, List<String> events) {
            super(name);
            this.events = events;
        }

        @Override
        public void evict(Object key) {
            events.add("evict " + key);
            super.evict(key);
        }
    }

    /** A transaction manager with no database that writes down when transactions begin and commit. */
    static final class RecordingTransactions extends AbstractPlatformTransactionManager {

        private static final long serialVersionUID = 1L;
        private final transient List<String> events;

        RecordingTransactions(List<String> events) {
            this.events = events;
        }

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            events.add("begin");
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            events.add("commit");
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            events.add("rollback");
        }
    }

    static List<String> changePriceInATransaction(boolean transactionAware) {
        return changePriceInATransaction(transactionAware, false);
    }

    static List<String> changePriceInATransaction(boolean transactionAware, boolean rollBack) {
        List<String> events = new CopyOnWriteArrayList<>();
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(new RecordingCache("products", events)));
        manager.afterPropertiesSet();
        CacheManager used = transactionAware ? new TransactionAwareCacheManagerProxy(manager) : manager;
        try (AnnotationConfigApplicationContext context = TestCaches.start(used, new CountingSource())) {
            ProductCatalogue catalogue = context.getBean(ProductCatalogue.class);
            new TransactionTemplate(new RecordingTransactions(events))
                    .executeWithoutResult(status -> {
                        catalogue.changePrice("RUN-9", 2_999_00);
                        if (rollBack) {
                            status.setRollbackOnly();
                        }
                    });
        }
        return new ArrayList<>(events);
    }

    /** Between the eviction and the commit, a reader still sees the old row, and can cache it again. */
    @Test
    void theEvictionHappensBeforeTheTransactionCommits() {
        assertThat(changePriceInATransaction(false)).containsExactly("begin", "evict RUN-9", "commit");
    }

    @Test
    void aTransactionAwareCacheEvictsAfterTheCommit() {
        assertThat(changePriceInATransaction(true)).containsExactly("begin", "commit", "evict RUN-9");
    }

    @Test
    void aTransactionAwareCacheEvictsNothingOnRollback() {
        assertThat(changePriceInATransaction(true, true)).containsExactly("begin", "rollback");
    }
    // endregion before-commit

    // region redis-down
    /** The same cache manager, but with Spring's default error handler, which rethrows. */
    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    static class NoErrorHandler {

        @Bean
        RedisCacheManager cacheManager(RedisConnectionFactory redis) {
            return new CacheConfig().cacheManager(redis);
        }
    }

    @Test
    void withTheDefaultErrorHandlerRedisBeingDownBreaksTheRead() {
        CountingSource source = new CountingSource();
        try (AnnotationConfigApplicationContext context = TestCaches.startOnRedis(
                NoErrorHandler.class, TestCaches.redisThatIsDown(), source)) {
            ProductCatalogue catalogue = context.getBean(ProductCatalogue.class);

            assertThatThrownBy(() -> catalogue.product("RUN-9")).isInstanceOf(RedisConnectionFailureException.class);
            assertThat(source.loads()).isZero();   // the database was fine, and never asked
        }
    }
    // endregion redis-down

    // region old-format
    /** Product after a release that added a number. Entries written by the old release are still in Redis. */
    record ProductWithLimit(String sku, String name, long pricePaise, int maxPerOrder) {}

    /** Product after a release that added a text field instead. */
    record ProductWithBadge(String sku, String name, long pricePaise, String badge) {}

    static final byte[] OLD_ENTRY = new JacksonJsonRedisSerializer<>(Product.class)
            .serialize(new Product("RUN-9", "Trail runner", 3_499_00));

    @Test
    void anOldEntryCannotBeReadOnceANumberFieldIsAdded() {
        assertThatThrownBy(() -> new JacksonJsonRedisSerializer<>(ProductWithLimit.class).deserialize(OLD_ENTRY))
                .isInstanceOf(SerializationException.class)
                .hasMessageContaining("Cannot map `null` into type `int`");
    }

    @Test
    void anOldEntryReadsWithANullOnceATextFieldIsAdded() {
        assertThat(new JacksonJsonRedisSerializer<>(ProductWithBadge.class).deserialize(OLD_ENTRY))
                .isEqualTo(new ProductWithBadge("RUN-9", "Trail runner", 3_499_00, null));
    }
    // endregion old-format
}
