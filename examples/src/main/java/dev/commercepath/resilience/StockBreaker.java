package dev.commercepath.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import java.time.Clock;
import java.time.Duration;
import org.springframework.web.client.HttpClientErrorException;

/** When checkout stops calling a failing stock service for a while. */
public final class StockBreaker {

    private StockBreaker() {}

    // region breaker-config
    public static CircuitBreakerConfig config(Clock clock) {
        return CircuitBreakerConfig.custom()
                .slidingWindow(20, 10, SlidingWindowType.COUNT_BASED)   // the last 20 calls, judged from 10 calls
                .failureRateThreshold(50)                               // open when half of them failed
                .waitDurationInOpenState(Duration.ofSeconds(30))        // then fail fast for 30 seconds
                .permittedNumberOfCallsInHalfOpenState(3)               // then let 3 trial calls through
                .ignoreExceptions(HttpClientErrorException.class)       // a 404 is an answer, not a sick service
                .clock(clock)
                .build();
    }
    // endregion breaker-config
}
