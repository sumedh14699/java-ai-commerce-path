package dev.commercepath.resilience;

import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.web.client.RestClient;

/** "Customers also bought": nice to have, and never allowed to use up checkout's threads. */
public class Recommendations {

    private final RestClient rest;

    public Recommendations(RestClient rest) {
        this.rest = rest;
    }

    // region bulkhead
    /** At most two calls at a time; a third is refused at once with InvocationRejectedException. */
    @ConcurrencyLimit(limit = 2, policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public List<String> forProduct(String sku) {
        List<String> skus = rest.get().uri("/recommendations/{sku}", sku).retrieve()
                .body(new ParameterizedTypeReference<List<String>>() {});
        return skus == null ? List.of() : skus;
    }
    // endregion bulkhead
}
