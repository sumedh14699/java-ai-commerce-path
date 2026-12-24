package dev.commercepath.spring.caching;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

/** A Redis cache for products, set up by hand. With Spring Boot, the same settings go in a customizer bean. */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    // region manager
    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory redis) {
        RedisCacheWriter writer = RedisCacheWriter.create(redis, settings -> settings.immediateWrites());
        return RedisCacheManager.builder(writer)
                .withCacheConfiguration("products", products())
                .disableCreateOnMissingCache()   // a misspelt cache name fails at once, instead of making a new cache
                .transactionAware()              // puts and evictions wait for the surrounding transaction to commit
                .build();
    }

    static RedisCacheConfiguration products() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("v1:")      // change it when Product changes shape: old entries are not read
                .entryTtl(new JitteredTtl(Duration.ofMinutes(10), 0.1, () -> ThreadLocalRandom.current().nextDouble()))
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(Product.class)));
    }
    // endregion manager

    // region errors
    /** If Redis fails, log it and read from the database. The page gets slower; it does not break. */
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler(false);
    }
    // endregion errors
}
