package dev.commercepath.spring.caching;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// region source
/** A fake database that counts how often it is read. A test can make each read wait, to line up a race. */
final class CountingSource implements ProductSource {

    private final Map<String, Product> rows = new ConcurrentHashMap<>();
    private final AtomicInteger loads = new AtomicInteger();
    private volatile Runnable afterRead = () -> {};

    CountingSource() {
        rows.put("RUN-9", new Product("RUN-9", "Trail runner", 3_499_00));
        rows.put("SOX-1", new Product("SOX-1", "Running socks", 449_00));
    }

    @Override
    public Optional<Product> find(String sku) {
        loads.incrementAndGet();
        Product row = rows.get(sku);
        afterRead.run();   // the row is read; a paused reader keeps holding this copy
        return Optional.ofNullable(row);
    }

    @Override
    public void changePrice(String sku, long pricePaise) {
        rows.computeIfPresent(sku, (key, row) -> new Product(row.sku(), row.name(), pricePaise));
    }

    int loads() {
        return loads.get();
    }

    void afterEachRead(Runnable hook) {
        afterRead = hook;
    }

    /**
     * Each read waits until `readers` reads are in progress, or two seconds pass. If the cache lets every caller
     * load, they all arrive and the count is `readers`. If it lets one load, that one waits out the timeout.
     */
    void holdReadsUntil(int readers) {
        CountDownLatch arrived = new CountDownLatch(readers);
        afterEachRead(() -> {
            arrived.countDown();
            await(arrived, 2);
        });
    }

    static void await(CountDownLatch latch, int seconds) {
        try {
            latch.await(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
// endregion source
