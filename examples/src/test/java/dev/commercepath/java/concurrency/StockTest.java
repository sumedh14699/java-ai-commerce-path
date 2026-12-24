package dev.commercepath.java.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class StockTest {

    @Test
    void reservesWhileStockLasts() {
        Stock stock = new Stock(Map.of("RUN-9", 3));
        assertThat(stock.reserve("RUN-9", 2)).isTrue();
        assertThat(stock.reserve("RUN-9", 2)).isFalse();   // only 1 left
        assertThat(stock.reserve("RUN-9", 1)).isTrue();
        assertThat(stock.available("RUN-9")).isZero();
        stock.release("RUN-9", 2);
        assertThat(stock.available("RUN-9")).isEqualTo(2);
    }

    @Test
    void handlesUnknownSkusAndBadQuantities() {
        Stock stock = new Stock(Map.of());
        assertThat(stock.reserve("NOPE", 1)).isFalse();
        assertThat(stock.available("NOPE")).isZero();
        assertThatIllegalArgumentException().isThrownBy(() -> stock.reserve("NOPE", 0));
        assertThatIllegalArgumentException().isThrownBy(() -> stock.release("NOPE", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Stock(Map.of("RUN-9", -1)));
    }

    // region never-oversells
    @Test
    void neverSellsMoreThanItHasUnderContention() throws Exception {
        Stock stock = new Stock(Map.of("RUN-9", 100));
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> buyers = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (int b = 0; b < 8; b++) {
                buyers.add(executor.submit(() -> {
                    start.await();   // release all eight threads together
                    int bought = 0;
                    for (int i = 0; i < 50; i++) {
                        if (stock.reserve("RUN-9", 1)) {
                            bought++;
                        }
                    }
                    return bought;
                }));
            }
            start.countDown();
            int sold = 0;
            for (Future<Integer> buyer : buyers) {
                sold += buyer.get();
            }
            assertThat(sold).isEqualTo(100);   // 400 attempts, exactly 100 units
            assertThat(stock.available("RUN-9")).isZero();
        }
    }
    // endregion never-oversells
}
