package dev.commercepath.resilience;

import java.time.Duration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/** When checkout tries a stock call again, and how long it waits between tries. */
public final class StockRetries {

    private StockRetries() {}

    // region retry-policy
    public static RetryPolicy policy() {
        return RetryPolicy.builder()
                .includes(HttpServerErrorException.ServiceUnavailable.class,   // 503: the service says try later
                        ResourceAccessException.class)                          // no answer in time, or no connection
                .maxRetries(2)                                                  // 3 attempts in all
                .delay(Duration.ofMillis(100))
                .multiplier(2)                                                  // 100 ms, then 200 ms, before jitter
                .jitter(Duration.ofMillis(50))                                  // so callers do not retry in step
                .build();
    }
    // endregion retry-policy
}
