package dev.commercepath.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/** How long checkouts take, kept so the slow ones stay visible. */
public final class CheckoutTimer {

    private CheckoutTimer() {}

    // region timer
    public static Timer register(MeterRegistry meters) {
        return Timer.builder("checkout.duration")
                .description("Time from pressing Pay to the order being placed")
                .publishPercentiles(0.5, 0.99)   // worked out in this instance; cannot be combined across instances
                .publishPercentileHistogram()    // buckets that Prometheus or Atlas can combine across instances
                .register(meters);
    }
    // endregion timer
}
