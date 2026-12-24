package dev.commercepath.spring.caching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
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
        Long secondsLeft = raw.getExpire(KEY, TimeUnit.SECONDS);
        System.out.println("OBSERVED ttl seconds " + secondsLeft);
        assertThat(secondsLeft).isBetween(530L, 660L);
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

    // region redis-old-entry
    /** An entry written by an older release, before pricePaise existed, under the same versioned key. */
    @Test
    void anEntryInAnOldFormatIsHandledByTheErrorHandler() {
        raw.opsForValue().set(KEY, "{\"sku\":\"RUN-9\",\"name\":\"Trail runner\"}");
        ProductCatalogue catalogue = instance(CacheConfig.class);

        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
        assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);

        System.out.println("OBSERVED old entry: loads " + source.loads() + ", stored " + raw.opsForValue().get(KEY));
    }
    // endregion redis-old-entry

    // region redis-stampede
    /** The catalogue's manager, but with a writer that takes a lock in Redis. */
    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    static class LockingCache {

        @Bean
        RedisCacheManager cacheManager(RedisConnectionFactory redis) {
            RedisCacheWriter writer = RedisCacheWriter.create(redis, settings -> settings.immediateWrites().enableLocking());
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
        int loads = loadsForSixteenCallers(CacheConfig.class, 1);
        System.out.println("OBSERVED lock-free, one copy: " + loads);
        assertThat(loads).isEqualTo(16);
    }

    @Test
    void theLockingWriterLetsOneCallerLoad() throws Exception {
        int loads = loadsForSixteenCallers(LockingCache.class, 1);
        System.out.println("OBSERVED locking, one copy: " + loads);
        assertThat(loads).isEqualTo(1);
    }

    @Test
    void theLockingWriterLetsOneCallerLoadAcrossTwoCopies() throws Exception {
        int loads = loadsForSixteenCallers(LockingCache.class, 2);
        System.out.println("OBSERVED locking, two copies: " + loads);
        assertThat(loads).isEqualTo(1);
    }
    // endregion redis-stampede
}
