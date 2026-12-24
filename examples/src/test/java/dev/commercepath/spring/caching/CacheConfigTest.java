package dev.commercepath.spring.caching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

/** These tests need no Redis: the settings are checked directly, and "down" is a port where nothing listens. */
class CacheConfigTest {

    // region config-test
    @Test
    void productsAreJsonUnderAVersionedNameWithAJitteredLifetime() {
        RedisCacheConfiguration products = CacheConfig.products();

        assertThat(products.getKeyPrefixFor("products")).isEqualTo("v1:products::");
        assertThat(products.getTtlFunction()).isInstanceOf(JitteredTtl.class);
        assertThat(products.getAllowCacheNullValues()).isFalse();

        ByteBuffer stored = products.getValueSerializationPair().write(new Product("RUN-9", "Trail runner", 3_499_00));
        assertThat(StandardCharsets.UTF_8.decode(stored).toString())
                .isEqualTo("{\"sku\":\"RUN-9\",\"name\":\"Trail runner\",\"pricePaise\":349900}");
    }

    @Test
    void onlyTheProductsCacheExistsAndItWaitsForCommits() {
        try (AnnotationConfigApplicationContext context = TestCaches.startOnRedis(
                CacheConfig.class, TestCaches.redisThatIsDown(), new CountingSource())) {
            CacheManager manager = context.getBean(CacheManager.class);

            assertThat(manager.getCache("products")).isInstanceOf(TransactionAwareCacheDecorator.class);
            assertThat(manager.getCache("prodcuts")).isNull();
        }
    }

    static class Misspelt {

        @Cacheable("prodcuts")
        public Product product(String sku) {
            return new Product(sku, "Trail runner", 3_499_00);
        }
    }

    @Test
    void aMisspeltCacheNameFailsOnTheFirstCall() {
        try (AnnotationConfigApplicationContext context = TestCaches.startOnRedis(
                CacheConfig.class, TestCaches.redisThatIsDown(), new CountingSource(), Misspelt.class)) {
            Misspelt misspelt = context.getBean(Misspelt.class);

            assertThatThrownBy(() -> misspelt.product("RUN-9"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("prodcuts");
        }
    }
    // endregion config-test

    // region errors-test
    @Test
    void whenRedisIsDownReadsGoToTheDatabase() {
        CountingSource source = new CountingSource();
        try (AnnotationConfigApplicationContext context = TestCaches.startOnRedis(
                CacheConfig.class, TestCaches.redisThatIsDown(), source)) {
            ProductCatalogue catalogue = context.getBean(ProductCatalogue.class);

            assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
            assertThat(catalogue.product("RUN-9").pricePaise()).isEqualTo(3_499_00);
            assertThat(source.loads()).isEqualTo(2);   // slower, because nothing is cached, but working
        }
    }
    // endregion errors-test
}
