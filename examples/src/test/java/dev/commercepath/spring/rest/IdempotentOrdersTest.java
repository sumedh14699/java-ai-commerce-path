package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class IdempotentOrdersTest {

    static final Map<String, Catalogue.Product> PRODUCTS = Map.of(
            "RUN-9", new Catalogue.Product("RUN-9", "Trail running shoe", 3_999_00),
            "SOX-1", new Catalogue.Product("SOX-1", "Running socks", 199_00));

    static final Catalogue CATALOGUE = sku -> Optional.ofNullable(PRODUCTS.get(sku));

    static final String KEY = "8e03978e-40d5-43e8-bc93-6894a57f9324";

    static OrderRequest order(String customer, int shoes) {
        return new OrderRequest(customer, List.of(new OrderRequest.Line("RUN-9", shoes)));
    }

    // region replay
    @Test
    void aRetryWithTheSameKeyAndRequestReturnsTheFirstOrder() {
        IdempotentOrders orders = new IdempotentOrders(CATALOGUE);

        IdempotentOrders.Placed first = orders.place(KEY, order("c-42", 1));
        IdempotentOrders.Placed retry = orders.place(KEY, order("c-42", 1));

        assertThat(first.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();
        assertThat(retry.order()).isEqualTo(first.order());
    }

    @Test
    void theSameKeyWithADifferentRequestIsRefused() {
        IdempotentOrders orders = new IdempotentOrders(CATALOGUE);
        orders.place(KEY, order("c-42", 1));

        assertThatThrownBy(() -> orders.place(KEY, order("c-42", 2)))
                .isInstanceOf(IdempotentOrders.KeyReusedException.class);
    }
    // endregion replay

    @Test
    void keysAreScopedToTheCustomer() {
        IdempotentOrders orders = new IdempotentOrders(CATALOGUE);

        Order mine = orders.place(KEY, order("c-42", 1)).order();
        Order theirs = orders.place(KEY, order("c-77", 1)).order();

        assertThat(theirs.id()).isNotEqualTo(mine.id());
        assertThat(theirs.customerId()).isEqualTo("c-77");
    }

    @Test
    void aFailedRequestLeavesTheKeyFreeForTheCorrectedRequest() {
        IdempotentOrders orders = new IdempotentOrders(CATALOGUE);
        OrderRequest typo = new OrderRequest("c-42", List.of(new OrderRequest.Line("RUN-99", 1)));

        assertThatThrownBy(() -> orders.place(KEY, typo)).isInstanceOf(IdempotentOrders.UnknownSkuException.class);

        assertThat(orders.place(KEY, order("c-42", 1)).replayed()).isFalse();
    }

    // region in-progress
    @Test
    void aRetryWhileTheFirstRequestIsStillRunningGetsAConflict() throws Exception {
        CountDownLatch priceLookupStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Catalogue slow = sku -> {
            priceLookupStarted.countDown();
            await(release);                     // hold the first request inside create()
            return CATALOGUE.find(sku);
        };
        IdempotentOrders orders = new IdempotentOrders(slow);

        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<IdempotentOrders.Placed> first = pool.submit(() -> orders.place(KEY, order("c-42", 1)));
            assertThat(priceLookupStarted.await(5, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> orders.place(KEY, order("c-42", 1)))
                    .isInstanceOf(IdempotentOrders.RequestInProgressException.class);

            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS).replayed()).isFalse();
            assertThat(orders.place(KEY, order("c-42", 1)).replayed()).isTrue();   // now it is a plain retry
        }
    }
    // endregion in-progress

    // region concurrent
    @Test
    void manyRetriesAtTheSameMomentPlaceOneOrder() throws Exception {
        IdempotentOrders orders = new IdempotentOrders(CATALOGUE);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> results = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                results.add(pool.submit(() -> {
                    await(start);
                    try {
                        return orders.place(KEY, order("c-42", 1));
                    } catch (IdempotentOrders.RequestInProgressException e) {
                        return e;
                    }
                }));
            }
            start.countDown();

            List<String> placedIds = new ArrayList<>();
            int newOrders = 0;
            for (Future<Object> result : results) {
                if (result.get(5, TimeUnit.SECONDS) instanceof IdempotentOrders.Placed placed) {
                    placedIds.add(placed.order().id());
                    newOrders += placed.replayed() ? 0 : 1;
                }
            }
            assertThat(newOrders).isEqualTo(1);              // exactly one request placed an order
            assertThat(placedIds).containsOnly("ord-1");     // every other answer was that same order, or a 409
        }
    }
    // endregion concurrent

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
