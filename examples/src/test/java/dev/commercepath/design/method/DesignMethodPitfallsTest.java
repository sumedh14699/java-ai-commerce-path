package dev.commercepath.design.method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Each test is a shortcut that makes a design look fine on paper. */
class DesignMethodPitfallsTest {

    // region average
    @Test
    void sizingForTheAverageMissesTheBusiestHour() {
        double average = Estimate.perSecond(10_000_000);
        double busiestHour = Estimate.peak(average, 3);

        assertThat(average).isCloseTo(116, within(1.0));        // looks small
        assertThat(busiestHour).isCloseTo(347, within(1.0));    // what the system must survive
    }
    // endregion average

    // region held-connection
    @Test
    void callingTheCourierInsideATransactionMultipliesTheConnectionsInUse() {
        double reads = 347;

        double quickQuery = Estimate.inFlight(reads, Duration.ofMillis(10));
        double courierCallInside = Estimate.inFlight(reads, Duration.ofMillis(300));   // a 300 ms remote call holds the connection

        assertThat(quickQuery).isCloseTo(3.5, within(0.1));
        assertThat(courierCallInside).isCloseTo(104, within(1.0));   // 30 times as many connections busy at once
    }
    // endregion held-connection

    // region arrival-order
    /** The tempting version: the newest arrival is the current status. */
    static final class LastArrivalWins {
        final List<TrackingEvent> arrived = new ArrayList<>();

        void apply(TrackingEvent event) {
            arrived.add(event);
        }

        String status() {
            return arrived.getLast().status();
        }
    }

    @Test
    void trustingArrivalOrderShowsADeliveredOrderAsOutForDelivery() {
        LastArrivalWins page = new LastArrivalWins();

        page.apply(new TrackingEvent("ev-3", "ord-1", "DELIVERED", Instant.parse("2026-12-24T14:00:00Z")));
        page.apply(new TrackingEvent("ev-2", "ord-1", "OUT_FOR_DELIVERY", Instant.parse("2026-12-24T09:00:00Z")));

        assertThat(page.status()).isEqualTo("OUT_FOR_DELIVERY");   // the customer is told to wait for a parcel they have
    }
    // endregion arrival-order
}
