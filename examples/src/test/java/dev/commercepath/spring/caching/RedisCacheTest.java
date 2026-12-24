package dev.commercepath.spring.caching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The same catalogue on a real Redis. Needs Docker, so it runs in CI and is skipped where Docker is missing. */
@Testcontainers(disabledWithoutDocker = true)
class RedisCacheTest {

    static final String KEY = "v1:products::RUN-9";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8.12-alpine").withExposedPorts(6379);

    final CountingSource source = new CountingSource();
    final List<AnnotationConfigApplicationContext> contexts = new ArrayList<>();
    final ExecutorService pool = Executors.newFixedThreadPool(2);
    LettuceConnectionFactory rawConnection;
    StringRedisTemplate raw;

    static LettuceConnectionFactory redis() {
        return new LettuceConnectionFactory(new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
    }

    @BeforeEach
    void emptyRedis() {
        rawConnection = redis();
        rawConnection.afterPropertiesSet();
        rawConnection.start();
        raw = new StringRedisTemplate(rawConnection);
        raw.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    @AfterEach
    void stop() {
        pool.shutdownNow();
        contexts.forEach(AnnotationConfigApplicationContext::close);
        rawConnection.destroy();
    }

    /** One running copy of the application. */
    ProductCatalogue instance(Class<?> cacheConfig) {
        AnnotationConfigApplicationContext context = TestCaches.startOnRedis(cacheConfig, redis(), source);
        contexts.add(context);
        return context.getBean(ProductCatalogue.class);
    }

    // region redis-json
    @Test
    void aProductIsStoredAsJsonUnderTheVersionedKeyForAboutTenMinutes() {
        instance(CacheConfig.class).product("RUN-9");

        assertThat(raw.opsForValue().get(KEY)).isEqualTo("{\"sku\":\"RUN-9\",\"name\":\"Trail runner\",\"pricePaise\":349900}");
        assertThat(raw.getExpire(KEY, TimeUnit.SECONDS)).isBetween(530L, 660L);   // 10 minutes, give or take one
    }
    // endregion redis-json

    // region redis-evict
    /** With immediateWrites(), the eviction is done in Redis before changePrice returns. */
    @Test
    void changingThePriceRemovesTheEntryBeforeTheCallReturns() {
        ProductCatalogue catalogue = instance(CacheConfig.class);
        catalogue.product("RUN-9");

        catalogue.changePrice("RUN-9", 2_999_00);

        assertThat(raw.hasKey(KEY)).isFalse();
        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(2_999_00);
    }
    // endregion redis-evict

    // region redis-missed-evict
    /** Copy B cannot reach Redis when it changes the price; copy A, which can, keeps serving the old one. */
    @Test
    void anEvictionThatCouldNotReachRedisLeavesTheOldPriceForEveryone() {
        ProductCatalogue a = instance(CacheConfig.class);
        AnnotationConfigApplicationContext cutOff =
                TestCaches.startOnRedis(CacheConfig.class, TestCaches.redisThatIsDown(), source);
        contexts.add(cutOff);
        ProductCatalogue b = cutOff.getBean(ProductCatalogue.class);
        a.product("RUN-9");

        b.changePrice("RUN-9", 2_999_00);   // committed in the database; the eviction failed and was logged

        assertThat(a.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
        assertThat(raw.getExpire(KEY, TimeUnit.SECONDS)).isPositive();   // until this runs out
    }
    // endregion redis-missed-evict

    // region redis-old-entry
    /** An entry written by an older release, before pricePaise existed, under the same key and with its TTL. */
    @Test
    void anEntryInAnOldFormatSendsEveryReadToTheDatabaseUntilItExpires() {
        String old = "{\"sku\":\"RUN-9\",\"name\":\"Trail runner\"}";
        raw.opsForValue().set(KEY, old, Duration.ofMinutes(10));
        ProductCatalogue catalogue = instance(CacheConfig.class);

        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);

        assertThat(source.loads()).isEqualTo(2);                  // each read failed in the cache, and was logged
        assertThat(raw.opsForValue().get(KEY)).isEqualTo(old);    // the broken entry is never replaced
    }
    // endregion redis-old-entry

    // region redis-stampede
    /**
     * The catalogue's manager, but with a writer that takes a lock in Redis. The lock gets a timeout: without one,
     * a copy that dies while loading leaves the whole cache locked.
     */
    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    static class LockingCache {

        @Bean
        RedisCacheManager cacheManager(RedisConnectionFactory redis) {
            RedisCacheWriter writer = RedisCacheWriter.create(redis, settings -> settings.immediateWrites()
                    .enableLocking(lock -> lock.lockTimeout(RedisCacheWriter.TtlFunction.just(Duration.ofSeconds(5)))));
            return RedisCacheManager.builder(writer).withCacheConfiguration("products", CacheConfig.products()).build();
        }
    }

    /** Sixteen requests for a cold key at the same moment, spread over one or two running copies. */
    int loadsForSixteenCallers(Class<?> cacheConfig, int instances) throws Exception {
        List<ProductCatalogue> copies = new ArrayList<>();
        for (int i = 0; i < instances; i++) {
            copies.add(instance(cacheConfig));
        }
        source.holdReadsUntil(16);
        List<Supplier<Product>> calls = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            ProductCatalogue copy = copies.get(i % instances);
            calls.add(() -> copy.product("RUN-9"));
        }
        TestCaches.together(calls);
        return source.loads();
    }

    @Test
    void theDefaultWriterLetsEveryCallerLoadEvenWithSync() throws Exception {
        assertThat(loadsForSixteenCallers(CacheConfig.class, 1)).isEqualTo(16);
    }

    @Test
    void theLockingWriterLetsOneCallerLoad() throws Exception {
        assertThat(loadsForSixteenCallers(LockingCache.class, 1)).isEqualTo(1);
    }

    @Test
    void theLockingWriterLetsOneCallerLoadAcrossTwoCopies() throws Exception {
        assertThat(loadsForSixteenCallers(LockingCache.class, 2)).isEqualTo(1);
    }
    // endregion redis-stampede

    // region redis-lock
    /** The locking writer with its default settings, as the Spring Data Redis documentation shows it. */
    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    static class DefaultLockingCache {

        @Bean
        RedisCacheManager cacheManager(RedisConnectionFactory redis) {
            RedisCacheWriter writer = RedisCacheWriter.create(redis, settings -> settings.immediateWrites().enableLocking());
            return RedisCacheManager.builder(writer).withCacheConfiguration("products", CacheConfig.products()).build();
        }
    }

    /** Starts loading RUN-9 on another thread and returns once the load holds the lock and is paused. */
    Future<Product> startASlowLoad(ProductCatalogue catalogue, CountDownLatch release) throws InterruptedException {
        CountDownLatch loading = new CountDownLatch(1);
        source.afterEachRead(() -> {
            loading.countDown();
            CountingSource.await(release, 15);
        });
        Future<Product> load = pool.submit(() -> catalogue.product("RUN-9"));
        assertThat(loading.await(5, TimeUnit.SECONDS)).isTrue();
        source.afterEachRead(() -> {});
        return load;
    }

    @Test
    void withTheLockingWriterEvenAHitForAnotherProductWaitsForTheLoad() throws Exception {
        ProductCatalogue catalogue = instance(LockingCache.class);
        catalogue.product("SOX-1");                                    // cached before the slow load starts
        CountDownLatch release = new CountDownLatch(1);
        Future<Product> load = startASlowLoad(catalogue, release);

        Future<Product> hit = pool.submit(() -> catalogue.product("SOX-1"));
        assertThatThrownBy(() -> hit.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);

        release.countDown();
        assertThat(hit.get(5, TimeUnit.SECONDS).sku()).isEqualTo("SOX-1");
        assertThat(load.get(5, TimeUnit.SECONDS).sku()).isEqualTo("RUN-9");
        assertThat(source.loads()).isEqualTo(2);                       // SOX-1 once, RUN-9 once: the hit was a hit
    }

    @Test
    void byDefaultTheLockNeverExpires() throws Exception {
        ProductCatalogue catalogue = instance(DefaultLockingCache.class);
        CountDownLatch release = new CountDownLatch(1);
        Future<Product> load = startASlowLoad(catalogue, release);

        assertThat(raw.hasKey("products~lock")).isTrue();
        assertThat(raw.getExpire("products~lock", TimeUnit.SECONDS)).isEqualTo(-1L);   // -1: no expiry set

        release.countDown();
        load.get(5, TimeUnit.SECONDS);
    }

    @Test
    void withATimeoutAStuckLoadBlocksTheCacheOnlyUntilTheLockExpires() throws Exception {
        ProductCatalogue catalogue = instance(LockingCache.class);
        catalogue.product("SOX-1");
        CountDownLatch release = new CountDownLatch(1);
        Future<Product> load = startASlowLoad(catalogue, release);   // plays a copy that hangs while loading

        Future<Product> hit = pool.submit(() -> catalogue.product("SOX-1"));
        assertThat(hit.get(10, TimeUnit.SECONDS).sku()).isEqualTo("SOX-1");
        assertThat(load.isDone()).isFalse();                         // the stuck load still has not finished

        release.countDown();
        load.get(5, TimeUnit.SECONDS);
    }
    // endregion redis-lock
}
