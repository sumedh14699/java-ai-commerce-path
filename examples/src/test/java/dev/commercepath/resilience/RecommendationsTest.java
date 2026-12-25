package dev.commercepath.resilience;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.resilience.InvocationRejectedException;

class RecommendationsTest {

    final CountDownLatch recommendationsRecover = new CountDownLatch(1);
    final FakeServer slowRecommendations = new FakeServer(exchange -> {
        try {
            recommendationsRecover.await(30, TimeUnit.SECONDS);   // hangs until the test lets it go
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        FakeServer.reply(exchange, 200, "[\"SOX-1\"]");
    });
    final FakeServer stockService = new FakeServer(exchange -> FakeServer.reply(exchange, 200, "7"));
    final ExecutorService requestThreads = Executors.newFixedThreadPool(3);   // a small web server's worker threads

    @BeforeAll
    static void warmUp() {
        FakeServer.warmUp();
    }

    @AfterEach
    void stop() {
        recommendationsRecover.countDown();
        requestThreads.shutdownNow();
        slowRecommendations.close();
        stockService.close();
    }

    /** A product page: recommendations are optional, so a refusal shows the page without them. */
    static List<String> productPage(Recommendations recommendations) {
        try {
            return recommendations.forProduct("RUN-9");
        } catch (InvocationRejectedException busy) {
            return List.of();
        }
    }

    // region bulkhead-test
    @Test
    void slowRecommendationsCannotTakeTheThreadsCheckoutNeeds() throws Exception {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(ResilienceConfig.class);
            context.registerBean(Recommendations.class, () -> new Recommendations(
                    StockClient.restClient(slowRecommendations.url(), Duration.ofSeconds(1), Duration.ofSeconds(30))));
            context.refresh();
            Recommendations recommendations = context.getBean(Recommendations.class);
            StockClient stock = new StockClient(StockClient.restClient(stockService.url(), Duration.ofSeconds(1), Duration.ofSeconds(5)));

            List<Future<List<String>>> pages = List.of(
                    requestThreads.submit(() -> productPage(recommendations)),
                    requestThreads.submit(() -> productPage(recommendations)),
                    requestThreads.submit(() -> productPage(recommendations)));
            Future<Integer> checkout = requestThreads.submit(() -> stock.available("RUN-9"));

            assertThat(checkout.get(10, TimeUnit.SECONDS)).isEqualTo(7);   // the third page was refused, freeing a thread
            slowRecommendations.awaitCalls(2);
            assertThat(slowRecommendations.calls).hasValue(2);   // two pages wait; the limit let no third call through
            assertThat(pages.stream().filter(Future::isDone).toList()).hasSize(1);
        }
    }
    // endregion bulkhead-test
}
