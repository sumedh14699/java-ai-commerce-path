package dev.commercepath.spring.core;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

// region lifecycle
/**
 * A cache warmed when the application starts and cleared when it stops. It uses all three styles of init and
 * destroy callback, and records the order they run in, so a test can check it.
 */
public class PriceCache implements InitializingBean, DisposableBean {

    private final CartPricer.PriceList source;
    private final List<String> events = new ArrayList<>();
    private final Map<String, Long> prices = new ConcurrentHashMap<>();

    public PriceCache(CartPricer.PriceList source) {
        this.source = source;
        events.add("constructor");
    }

    @PostConstruct
    void warm() {
        prices.put("RUN-9", source.pricePaise("RUN-9"));   // dependencies are ready here
        events.add("@PostConstruct");
    }

    @Override
    public void afterPropertiesSet() {
        events.add("afterPropertiesSet");
    }

    /** Named as the bean's initMethod in its @Bean annotation. */
    void init() {
        events.add("initMethod");
    }

    @PreDestroy
    void flush() {
        prices.clear();
        events.add("@PreDestroy");
    }

    @Override
    public void destroy() {
        events.add("destroy");
    }

    /** Named as the bean's destroyMethod in its @Bean annotation. */
    void close() {
        events.add("destroyMethod");
    }
    // endregion lifecycle

    public List<String> events() {
        return List.copyOf(events);
    }

    public Long cached(String sku) {
        return prices.get(sku);
    }
}
