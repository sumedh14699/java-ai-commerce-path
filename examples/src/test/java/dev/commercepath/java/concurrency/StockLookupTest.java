package dev.commercepath.java.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StockLookupTest {

    @Test
    void returnsStockInTheOrderAsked() throws Exception {
        Map<String, Integer> stock = StockLookup.stockFor(List.of("RUN-9", "CAP-1"), sku -> sku.length());
        assertThat(stock).containsExactly(Map.entry("RUN-9", 5), Map.entry("CAP-1", 5));
        assertThat(StockLookup.stockFor(List.of(), sku -> 1)).isEmpty();
        assertThat(StockLookup.stockFor(List.of("RUN-9", "RUN-9"), sku -> 3)).containsOnlyKeys("RUN-9");
    }

    // region virtual-many
    @Test
    void runsTenThousandBlockingCallsOnVirtualThreads() throws Exception {
        Set<Boolean> virtual = ConcurrentHashMap.newKeySet();
        List<String> skus = IntStream.range(0, 10_000).mapToObj(i -> "SKU-" + i).toList();
        Map<String, Integer> stock = StockLookup.stockFor(skus, sku -> {
            virtual.add(Thread.currentThread().isVirtual());
            try {
                Thread.sleep(20);   // stands in for a network call
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return 1;
        });
        assertThat(stock).hasSize(10_000);
        assertThat(virtual).containsExactly(true);
        // 10,000 calls of 20 ms on a pool of 100 platform threads would need at least 2 seconds.
    }
    // endregion virtual-many

    @Test
    void passesOnAFailedCall() {
        assertThatThrownBy(() -> StockLookup.stockFor(List.of("RUN-9", "BAD"), sku -> {
            if (sku.equals("BAD")) {
                throw new IllegalStateException("stock service timed out");
            }
            return 1;
        })).isInstanceOf(ExecutionException.class).hasRootCauseMessage("stock service timed out");
    }
}
