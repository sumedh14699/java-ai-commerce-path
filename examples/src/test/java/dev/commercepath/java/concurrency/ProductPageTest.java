package dev.commercepath.java.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.java.concurrency.ProductPage.View;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ProductPageTest {

    /** Fake services. Each call can be made to wait, so the tests control the timing. */
    static class FakeServices implements ProductPage.Services {
        final CyclicBarrier allThreeStarted;
        final CountDownLatch reviewsMayReturn;
        boolean priceFails;
        boolean reviewsFail;

        FakeServices(CyclicBarrier allThreeStarted, CountDownLatch reviewsMayReturn) {
            this.allThreeStarted = allThreeStarted;
            this.reviewsMayReturn = reviewsMayReturn;
        }

        void meet() {
            if (allThreeStarted == null) {
                return;
            }
            try {
                allThreeStarted.await(5, TimeUnit.SECONDS);   // only passes if all three run at once
            } catch (Exception e) {
                throw new IllegalStateException("the calls did not run at the same time", e);
            }
        }

        @Override
        public long pricePaise(String sku) {
            meet();
            if (priceFails) {
                throw new IllegalStateException("pricing is down");
            }
            return 3_499_00;
        }

        @Override
        public int stock(String sku) {
            meet();
            return 7;
        }

        @Override
        public List<String> reviews(String sku) {
            meet();
            try {
                reviewsMayReturn.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (reviewsFail) {
                throw new IllegalStateException("reviews are down");
            }
            return List.of("Light and comfortable");
        }
    }

    @Test
    void callsTheThreeServicesAtTheSameTime() {
        FakeServices services = new FakeServices(new CyclicBarrier(3), new CountDownLatch(0));
        try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
            View view = new ProductPage(services, executor, Duration.ofSeconds(5)).load("RUN-9").join();
            assertThat(view).isEqualTo(new View("RUN-9", 3_499_00, 7, List.of("Light and comfortable")));
        }
    }

    @Test
    void showsThePageWithoutReviewsWhenTheyAreSlow() {
        CountDownLatch never = new CountDownLatch(1);
        FakeServices services = new FakeServices(null, never);
        try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
            try {
                View view = new ProductPage(services, executor, Duration.ofMillis(50)).load("RUN-9").join();
                assertThat(view.reviews()).isEmpty();
                assertThat(view.pricePaise()).isEqualTo(3_499_00);
            } finally {
                never.countDown();   // let the slow call end before close() waits for it
            }
        }
    }

    @Test
    void showsThePageWithoutReviewsWhenTheyFail() {
        FakeServices services = new FakeServices(null, new CountDownLatch(0));
        services.reviewsFail = true;
        try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
            assertThat(new ProductPage(services, executor, Duration.ofSeconds(5)).load("RUN-9").join().reviews()).isEmpty();
        }
    }

    @Test
    void failsThePageWhenAPriceIsMissing() {
        FakeServices services = new FakeServices(null, new CountDownLatch(0));
        services.priceFails = true;
        try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
            assertThatThrownBy(() -> new ProductPage(services, executor, Duration.ofSeconds(5)).load("RUN-9").join())
                    .isInstanceOf(CompletionException.class)
                    .hasCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("pricing is down");
        }
    }

    @Test
    void loadsManyPagesOnVirtualThreads() {
        FakeServices services = new FakeServices(null, new CountDownLatch(0));
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            ProductPage page = new ProductPage(services, executor, Duration.ofSeconds(5));
            List<CompletableFuture<View>> loading = IntStream.range(0, 2_000).mapToObj(i -> page.load("SKU-" + i)).toList();
            List<View> views = loading.stream().map(CompletableFuture::join).toList();
            assertThat(views).hasSize(2_000).allMatch(v -> v.stock() == 7);
        }
    }
}
