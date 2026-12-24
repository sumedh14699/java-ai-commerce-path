package dev.commercepath.java.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class CartReservationsTest {

    @Test
    void reservesAWholeCartOrNothing() {
        CartReservations stock = new CartReservations(Map.of("RUN-9", 1, "SOCK-7", 5));
        assertThat(stock.reserve(Map.of("RUN-9", 1, "SOCK-7", 2))).isTrue();
        assertThat(stock.reserve(Map.of("RUN-9", 1, "SOCK-7", 2))).isFalse();   // no shoes left
        assertThat(stock.available("SOCK-7")).isEqualTo(3);                    // socks untouched by the failed cart
        assertThat(stock.reserve(Map.of("SOCK-7", 3))).isTrue();
    }

    @Test
    void handlesEmptyCartsAndUnknownSkus() {
        CartReservations stock = new CartReservations(Map.of("RUN-9", 1));
        assertThat(stock.reserve(Map.of())).isTrue();
        assertThat(stock.reserve(Map.of("RUN-9", 1, "NOPE", 1))).isFalse();
        assertThat(stock.available("RUN-9")).isEqualTo(1);
        assertThat(stock.available("NOPE")).isZero();
    }

    @Test
    void manyCartsAtOnceNeitherDeadlockNorOversell() throws Exception {
        Map<String, Integer> initial = Map.of("A", 200, "B", 200, "C", 200, "D", 200);
        CartReservations stock = new CartReservations(initial);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<int[]>> shoppers = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (int s = 0; s < 8; s++) {
                int seed = s;
                shoppers.add(executor.submit(() -> {
                    Random random = new Random(seed);
                    int[] taken = new int[4];
                    start.await();
                    for (int i = 0; i < 300; i++) {
                        String first = String.valueOf((char) ('A' + random.nextInt(4)));
                        String second = String.valueOf((char) ('A' + random.nextInt(4)));
                        Map<String, Integer> cart = first.equals(second) ? Map.of(first, 2) : Map.of(first, 1, second, 1);
                        if (stock.reserve(cart)) {
                            cart.forEach((sku, n) -> taken[sku.charAt(0) - 'A'] += n);
                        }
                    }
                    return taken;
                }));
            }
            start.countDown();
            int[] total = new int[4];
            for (Future<int[]> shopper : shoppers) {
                int[] taken = shopper.get(30, TimeUnit.SECONDS);   // a deadlock would time out here
                for (int i = 0; i < 4; i++) {
                    total[i] += taken[i];
                }
            }
            for (int i = 0; i < 4; i++) {
                String sku = String.valueOf((char) ('A' + i));
                assertThat(stock.available(sku)).isNotNegative();
                assertThat(stock.available(sku) + total[i]).isEqualTo(200);   // every unit accounted for
            }
        }
    }
}
