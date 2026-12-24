package dev.commercepath.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class CheckoutTimerTest {

    // region tail-test
    @Test
    void theAverageHidesTheSlowCheckoutsAndThe99thPercentileShowsThem() {
        Timer timer = CheckoutTimer.register(new SimpleMeterRegistry());
        for (int i = 0; i < 95; i++) {
            timer.record(Duration.ofMillis(200));
        }
        for (int i = 0; i < 5; i++) {
            timer.record(Duration.ofSeconds(8));   // 1 customer in 20 waits 8 seconds
        }

        double p99 = Arrays.stream(timer.takeSnapshot().percentileValues())
                .filter(p -> p.percentile() == 0.99).mapToDouble(p -> p.value(TimeUnit.MILLISECONDS)).findFirst().orElseThrow();
        assertThat(timer.mean(TimeUnit.MILLISECONDS)).isEqualTo(590.0);   // looks fine on a dashboard
        assertThat(p99).isGreaterThan(7_000);                              // about 8 s: the real experience
    }
    // endregion tail-test

}
