package dev.commercepath.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.CountAtBucket;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class CheckoutTimerTest {

    // region tail-test
    @Test
    void theAverageHidesTheSlowCheckoutsAndTheTargetBucketShowsThem() {
        Timer timer = CheckoutTimer.register(new SimpleMeterRegistry());
        for (int i = 0; i < 95; i++) {
            timer.record(Duration.ofMillis(200));
        }
        for (int i = 0; i < 5; i++) {
            timer.record(Duration.ofSeconds(8));   // 1 customer in 20 waits 8 seconds
        }

        // An in-memory registry keeps only the target bucket; Prometheus would also get the percentile buckets.
        CountAtBucket withinTarget = timer.takeSnapshot().histogramCounts()[0];   // checkouts within 2 seconds

        assertThat(timer.mean(TimeUnit.MILLISECONDS)).isEqualTo(590.0);    // looks fine on a dashboard
        assertThat(withinTarget.bucket(TimeUnit.MILLISECONDS)).isEqualTo(2_000.0);
        assertThat(withinTarget.count()).isEqualTo(95.0);                  // 1 checkout in 20 missed the target
        assertThat(timer.max(TimeUnit.MILLISECONDS)).isEqualTo(8_000.0);   // and the slowest took 8 seconds
    }
    // endregion tail-test

}
