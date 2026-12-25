package dev.commercepath.cloud.gcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class InMemoryStockIndexTest {

    @Test
    void keepsTheNewestVersionWhateverOrderEventsArriveIn() {
        InMemoryStockIndex index = new InMemoryStockIndex();

        assertThat(index.apply(new StockChanged("TR-2", 5, 1))).isTrue();
        assertThat(index.apply(new StockChanged("TR-2", 3, 3))).isTrue();
        assertThat(index.apply(new StockChanged("TR-2", 4, 2))).isFalse();
        assertThat(index.apply(new StockChanged("TR-2", 3, 3))).isFalse();

        assertThat(index.level("TR-2")).contains(new StockChanged("TR-2", 3, 3));
    }

    @Test
    void manyDeliveriesAtOnceStillEndOnTheNewest() {
        // Cloud Run sends up to 80 requests at once to one instance.
        InMemoryStockIndex index = new InMemoryStockIndex();
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            IntStream.rangeClosed(1, 500).forEach(version -> pool.submit(
                    () -> index.apply(new StockChanged("SP-1", version % 7, version))));
        }
        assertThat(index.level("SP-1")).hasValueSatisfying(
                level -> assertThat(level.version()).isEqualTo(500));
    }
}
