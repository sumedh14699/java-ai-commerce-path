package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.commercepath.design.method.Estimate;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class FlashSaleNumbersTest {

    // region numbers
    @Test
    void oneStockRowCannotTakeTheCrowd() {
        double buyersPerSecond = 200_000 / 60.0;                                 // assumed: 200,000 presses in the first minute
        double oneRowCanTake = Estimate.maxPerSecond(1, Duration.ofMillis(5));   // assumed: each sale holds the row's lock 5 ms

        assertThat(buyersPerSecond).isCloseTo(3_333, within(1.0));
        assertThat(oneRowCanTake).isEqualTo(200.0);   // so: turn most buyers away before they reach the database
    }
    // endregion numbers
}
