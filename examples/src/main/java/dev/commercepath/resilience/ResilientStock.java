package dev.commercepath.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

/** The stock client with a circuit breaker inside retries. */
public final class ResilientStock {

    private final StockClient client;
    private final CircuitBreaker breaker;
    private final RetryTemplate retry;

    public ResilientStock(StockClient client, CircuitBreaker breaker, RetryPolicy policy) {
        this.client = client;
        this.breaker = breaker;
        this.retry = new RetryTemplate(policy);
    }

    // region combined
    /**
     * Each attempt passes through the breaker, so it counts every failure. Once the breaker is open it throws
     * CallNotPermittedException, which the retry policy does not include, so the caller fails at once.
     */
    public int available(String sku) {
        return retry.invoke(() -> breaker.executeSupplier(() -> client.available(sku)));
    }
    // endregion combined
}
