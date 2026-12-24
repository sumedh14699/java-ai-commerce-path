package dev.commercepath.design.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.commercepath.design.method.Estimate;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class FlashSaleNumbersTest {

    // region numbers
    @Test
    void almostEveryBuyerWouldBeWastedWorkForTheDatabase() {
        Duration eachVisit = Duration.ofMillis(5);         // assumed: a visit holds a connection for 5 ms, and the
                                                           // stock row's lock too while units remain
        double buyersPerSecond = 200_000 / 60.0;           // assumed: 200,000 presses in the first minute
        double inTheFirstSecond = 200_000 * 0.25;          // assumed: a quarter of them press at 10:00:00

        assertThat(20 / Estimate.maxPerSecond(1, eachVisit))
                .isCloseTo(0.1, within(0.001));            // so: sold out in a tenth of a second
        assertThat(buyersPerSecond)
                .isCloseTo(3_333, within(1.0));            // so: then thousands a second that can only fail
        assertThat(Estimate.inFlight(inTheFirstSecond, eachVisit))
                .isCloseTo(250, within(0.5));              // so: 250 connections wanted at once, to sell nothing
    }
    // endregion numbers
}
