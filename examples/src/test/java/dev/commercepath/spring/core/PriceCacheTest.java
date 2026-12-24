package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class PriceCacheTest {

    // region order
    @Configuration(proxyBeanMethods = false)
    static class CacheConfig {
        @Bean(initMethod = "init", destroyMethod = "close")
        PriceCache priceCache() {
            return new PriceCache(sku -> 3_999_00L);
        }
    }

    @Test
    void lifecycleHooksRunInTheDocumentedOrder() {
        PriceCache cache;
        try (var context = new AnnotationConfigApplicationContext(CacheConfig.class)) {
            cache = context.getBean(PriceCache.class);

            assertThat(cache.events())
                    .containsExactly("constructor", "@PostConstruct", "afterPropertiesSet", "initMethod");
            assertThat(cache.cached("RUN-9")).isEqualTo(3_999_00L);   // warmed before anyone could use it
        }   // closing the context destroys its singletons

        assertThat(cache.events()).endsWith("@PreDestroy", "destroy", "destroyMethod");
        assertThat(cache.cached("RUN-9")).isNull();   // cleared on the way out
    }
    // endregion order
}
