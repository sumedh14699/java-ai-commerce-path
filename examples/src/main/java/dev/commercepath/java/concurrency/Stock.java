package dev.commercepath.java.concurrency;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Units available per SKU, safe to change from many threads at once without a lock. */
public final class Stock {

    private final Map<String, AtomicInteger> available = new ConcurrentHashMap<>();

    public Stock(Map<String, Integer> initial) {
        initial.forEach((sku, units) -> {
            if (units < 0) {
                throw new IllegalArgumentException("stock must not be negative for " + sku);
            }
            available.put(sku, new AtomicInteger(units));
        });
    }

    // region reserve
    /**
     * Takes quantity units if that many are left. compareAndSet changes the count only if it
     * still holds the value this thread read; if another thread got there first, read again.
     */
    public boolean reserve(String sku, int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1");
        }
        AtomicInteger units = available.get(sku);
        if (units == null) {
            return false;
        }
        while (true) {
            int now = units.get();
            if (now < quantity) {
                return false;
            }
            if (units.compareAndSet(now, now - quantity)) {
                return true;
            }
        }
    }
    // endregion reserve

    public void release(String sku, int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1");
        }
        AtomicInteger units = available.get(sku);
        if (units == null) {
            throw new IllegalArgumentException("unknown SKU " + sku);
        }
        units.addAndGet(quantity);
    }

    public int available(String sku) {
        AtomicInteger units = available.get(sku);
        return units == null ? 0 : units.get();
    }
}
