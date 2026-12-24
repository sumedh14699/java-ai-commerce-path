package dev.commercepath.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreaker.State;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/** Each test is a tempting setting, and what it does. */
class ResiliencePitfallsTest {

    @BeforeAll
    static void warmUp() {
        FakeServer.warmUp();
    }

    static StockClient client(FakeServer server) {
        return new StockClient(StockClient.restClient(server.url(), Duration.ofMillis(200), Duration.ofMillis(300)));
    }

    // region no-timeout
    @Test
    void withoutAReadTimeoutACallWaitsAsLongAsTheServiceDoes() throws Exception {
        CountDownLatch answer = new CountDownLatch(1);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try (FakeServer hanging = new FakeServer(exchange -> {
            try {
                answer.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            FakeServer.reply(exchange, 200, "7");
        })) {
            RestClient noTimeout = RestClient.builder().baseUrl(hanging.url())
                    .requestFactory(new JdkClientHttpRequestFactory()).build();
            Future<Integer> call = caller.submit(() -> new StockClient(noTimeout).available("RUN-9"));

            assertThatThrownBy(() -> call.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);   // still waiting
            answer.countDown();
            assertThat(call.get(5, TimeUnit.SECONDS)).isEqualTo(7);   // it would have waited 30 s, or forever
        } finally {
            answer.countDown();
            caller.shutdownNow();
        }
    }
    // endregion no-timeout

    // region retry-everything
    @Test
    void aPolicyWithoutIncludesRetriesEveryExceptionEvenABadRequest() {
        RetryTemplate retryAll = new RetryTemplate(RetryPolicy.builder().maxRetries(2).delay(Duration.ofMillis(1)).build());
        try (FakeServer server = new FakeServer(exchange -> FakeServer.reply(exchange, 400, "{}"))) {

            assertThatThrownBy(() -> retryAll.invoke(() -> client(server).available("RUN 9")))
                    .isInstanceOf(HttpClientErrorException.BadRequest.class);
            assertThat(server.calls).hasValue(3);
        }
    }
    // endregion retry-everything

    // region new-key
    @Test
    void aKeyMadeInsideTheRetriedCodeReservesTwice() {
        Set<String> keysSeen = ConcurrentHashMap.newKeySet();
        AtomicInteger reservations = new AtomicInteger();
        try (FakeServer server = new FakeServer(exchange -> {
            if (keysSeen.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"))) {
                if (reservations.incrementAndGet() == 1) {
                    FakeServer.pause(1_000);   // the first answer arrives after the client gave up
                }
            }
            FakeServer.reply(exchange, 201, "");
        })) {
            new RetryTemplate(StockRetries.policy())
                    .invoke(() -> client(server).reserve("RUN-9", 1, UUID.randomUUID().toString()));   // new key each try

            assertThat(reservations).hasValue(2);   // one customer, two units held
        }
    }
    // endregion new-key

    // region amplification
    @Test
    void twoLayersThatEachRetryThreeTimesSendNineRequests() {
        RetryTemplate checkoutRetries = new RetryTemplate(StockRetries.policy());
        RetryTemplate gatewayRetries = new RetryTemplate(StockRetries.policy());
        try (FakeServer down = new FakeServer(exchange -> FakeServer.reply(exchange, 503, "{}"))) {

            assertThatThrownBy(() -> gatewayRetries.invoke(
                    () -> checkoutRetries.invoke(() -> client(down).available("RUN-9"))))
                    .isInstanceOf(HttpServerErrorException.ServiceUnavailable.class);
            assertThat(down.calls).hasValue(9);   // with a third layer, 27
        }
    }
    // endregion amplification

    // region breaker-defaults
    @Test
    void withTheDefaultsNinetyNineFailuresInARowDoNotOpenTheBreaker() {
        CircuitBreaker defaults = CircuitBreaker.ofDefaults("stock");
        for (int i = 0; i < 99; i++) {
            defaults.onError(0, TimeUnit.MILLISECONDS, new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE));
        }
        assertThat(defaults.getState()).isEqualTo(State.CLOSED);   // it needs 100 calls before it judges

        defaults.onError(0, TimeUnit.MILLISECONDS, new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(defaults.getState()).isEqualTo(State.OPEN);

        CircuitBreakerConfig config = CircuitBreakerConfig.ofDefaults();
        assertThat(config.getMinimumNumberOfCalls()).isEqualTo(100);
        assertThat(config.getFailureRateThreshold()).isEqualTo(50f);
        assertThat(config.getWaitIntervalFunctionInOpenState().apply(1)).isEqualTo(60_000L);
    }

    @Test
    void withoutIgnoreExceptionsNotFoundAnswersOpenTheBreaker() {
        CircuitBreaker breaker = CircuitBreaker.of("stock", CircuitBreakerConfig.custom()
                .slidingWindow(10, 10, SlidingWindowType.COUNT_BASED).build());
        for (int i = 0; i < 10; i++) {
            try {
                breaker.executeSupplier(() -> {
                    throw new HttpClientErrorException(HttpStatus.NOT_FOUND);   // customers asking for retired SKUs
                });
            } catch (HttpClientErrorException expected) {
                // counted as a failure
            }
        }
        assertThat(breaker.getState()).isEqualTo(State.OPEN);
    }
    // endregion breaker-defaults

    // region blocking-limit
    /** The default policy is BLOCK: the third caller waits, and keeps its thread while it waits. */
    static class BlockingRecommendations extends Recommendations {
        BlockingRecommendations(RestClient rest) {
            super(rest);
        }

        @Override
        @ConcurrencyLimit(2)
        public List<String> forProduct(String sku) {
            return super.forProduct(sku);
        }
    }

    @Test
    void aBlockingLimitStillLetsSlowRecommendationsTakeEveryThread() throws Exception {
        CountDownLatch recover = new CountDownLatch(1);
        ExecutorService requestThreads = Executors.newFixedThreadPool(3);
        try (FakeServer slow = new FakeServer(exchange -> {
                    try {
                        recover.await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    FakeServer.reply(exchange, 200, "[]");
                });
                FakeServer stockService = new FakeServer(exchange -> FakeServer.reply(exchange, 200, "7"));
                AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(ResilienceConfig.class);
            context.registerBean(BlockingRecommendations.class, () -> new BlockingRecommendations(
                    StockClient.restClient(slow.url(), Duration.ofSeconds(1), Duration.ofSeconds(30))));
            context.refresh();
            Recommendations recommendations = context.getBean(BlockingRecommendations.class);
            StockClient stock = client(stockService);

            for (int i = 0; i < 3; i++) {
                requestThreads.submit(() -> recommendations.forProduct("RUN-9"));
            }
            Future<Integer> checkout = requestThreads.submit(() -> stock.available("RUN-9"));

            assertThatThrownBy(() -> checkout.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            slow.awaitCalls(2);
            assertThat(slow.calls).hasValue(2);   // the limit held, but the third thread is stuck waiting for it
        } finally {
            recover.countDown();
            requestThreads.shutdownNow();
        }
    }
    // endregion blocking-limit
}
