package dev.commercepath.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpServerErrorException;

class ResilientStockTest {

    @BeforeAll
    static void warmUp() {
        FakeServer.warmUp();
    }

    // region combined-test
    @Test
    void onceTheBreakerOpensCallsFailAtOnceWithoutReachingTheServiceOrRetrying() {
        try (FakeServer down = new FakeServer(exchange -> FakeServer.reply(exchange, 503, "{}"))) {
            StockClient client = new StockClient(StockClient.restClient(down.url(), Duration.ofMillis(200), Duration.ofMillis(300)));
            ResilientStock stock = new ResilientStock(client,
                    CircuitBreaker.of("stock", StockBreaker.config(new MutableClock())), StockRetries.policy());

            for (int call = 1; call <= 3; call++) {   // 3 attempts each: 9 failures, not yet enough to judge
                assertThatThrownBy(() -> stock.available("RUN-9")).isInstanceOf(HttpServerErrorException.class);
            }
            // The 10th attempt fails and opens the breaker; the 11th is refused and not retried.
            assertThatThrownBy(() -> stock.available("RUN-9")).isInstanceOf(CallNotPermittedException.class);
            assertThatThrownBy(() -> stock.available("RUN-9")).isInstanceOf(CallNotPermittedException.class);

            assertThat(down.calls).hasValue(10);
        }
    }
    // endregion combined-test
}
