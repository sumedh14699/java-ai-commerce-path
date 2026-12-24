package dev.commercepath.observability;

import io.micrometer.context.ContextExecutorService;
import io.micrometer.context.ContextSnapshotFactory;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/** Checks stock over HTTP, then sends the confirmation on another thread. All of it in one trace. */
public final class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    private final ObservationRegistry observations;
    private final RestClient stock;
    private final ExecutorService confirmations;

    public CheckoutService(ObservationRegistry observations, RestClient stock, ExecutorService confirmations) {
        this.observations = observations;
        this.stock = stock;
        this.confirmations = confirmations;
    }

    // region clients
    /** A client that records each call and sends the trace context in a traceparent header. */
    public static RestClient stockClient(String baseUrl, ObservationRegistry observations) {
        return RestClient.builder().baseUrl(baseUrl).observationRegistry(observations).build();
    }

    /** Threads that carry the caller's observation, and so its trace id, into each task. */
    public static ExecutorService confirmationThreads() {
        return ContextExecutorService.wrap(Executors.newFixedThreadPool(2), ContextSnapshotFactory.builder().build());
    }
    // endregion clients

    // region checkout
    public Future<?> checkout(String orderId, String paymentMethod) {
        return Observation.createNotStarted("checkout", observations)
                .lowCardinalityKeyValue("payment.method", paymentMethod)   // a few values: a metric tag too
                .highCardinalityKeyValue("order.id", orderId)               // one per order: on the span only
                .observe(() -> {
                    Integer units = stock.get().uri("/stock/{sku}", "RUN-9").retrieve().body(Integer.class);
                    log.info("order {} checked out, {} units left", orderId, units);
                    return confirmations.submit(() -> log.info("confirmation sent for order {}", orderId));
                });
    }
    // endregion checkout
}
