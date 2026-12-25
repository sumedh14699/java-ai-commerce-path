package dev.commercepath.cloud.gcp;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** A stock index in memory. A real one writes to the search store, with the same rule. */
@Component
public class InMemoryStockIndex implements StockIndex {

    private final Map<String, StockChanged> levels = new ConcurrentHashMap<>();

    // region apply
    @Override
    public boolean apply(StockChanged change) {
        AtomicBoolean applied = new AtomicBoolean();
        levels.compute(change.sku(), (sku, stored) -> {
            if (stored != null && stored.version() >= change.version()) {
                return stored; // a repeat, or older than what we have
            }
            applied.set(true);
            return change;
        });
        return applied.get();
    }
    // endregion apply

    public Optional<StockChanged> level(String sku) {
        return Optional.ofNullable(levels.get(sku));
    }
}
