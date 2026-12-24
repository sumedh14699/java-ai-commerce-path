package dev.commercepath.spring.caching;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/** Small helpers shared by the caching tests. */
final class TestCaches {

    private TestCaches() {}

    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    static class CachingOn {}

    /** A context with caching on, the given cache manager and source, and a ProductCatalogue. */
    static AnnotationConfigApplicationContext start(CacheManager manager, ProductSource source, Class<?>... more) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(CachingOn.class);
        if (more.length > 0) {
            context.register(more);
        }
        context.registerBean(CacheManager.class, () -> manager);
        context.registerBean(ProductSource.class, () -> source);
        context.registerBean(ProductCatalogue.class);
        context.refresh();
        return context;
    }

    /**
     * A context with the given configuration class, which must supply the cache manager, and a Redis
     * connection factory.
     */
    static AnnotationConfigApplicationContext startOnRedis(
            Class<?> config, LettuceConnectionFactory redis, ProductSource source, Class<?>... more) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(config);
        if (more.length > 0) {
            context.register(more);
        }
        context.registerBean(LettuceConnectionFactory.class, () -> redis);
        context.registerBean(ProductSource.class, () -> source);
        context.registerBean(ProductCatalogue.class);
        context.refresh();
        return context;
    }

    /** A Redis address where nothing listens, as when Redis is down. */
    static LettuceConnectionFactory redisThatIsDown() {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", port));
    }

    /** Runs the calls at the same moment, each on its own thread, and waits for all of them. */
    static void together(List<? extends Supplier<?>> calls) throws Exception {
        CyclicBarrier start = new CyclicBarrier(calls.size());
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            List<Future<?>> done = new ArrayList<>();
            for (Supplier<?> call : calls) {
                done.add(pool.submit(() -> {
                    start.await();
                    return call.get();
                }));
            }
            for (Future<?> future : done) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    static <T> List<Supplier<T>> times(int count, Supplier<T> call) {
        List<Supplier<T>> calls = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            calls.add(call);
        }
        return calls;
    }
}
