package dev.commercepath.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;

/** How long checkouts take, kept so the slow ones stay visible. */
public final class CheckoutTimer {

    private CheckoutTimer() {}

    // region timer
    public static Timer register(MeterRegistry meters) {
        return Timer.builder("checkout.duration")
                .description("Time from pressing Pay to the order being placed")
                .serviceLevelObjectives(Duration.ofSeconds(2))   // counts the checkouts within the 2-second target
                .publishPercentileHistogram()                    // buckets for Prometheus or Atlas to work out percentiles
                .register(meters);
    }
    // endregion timer
}
