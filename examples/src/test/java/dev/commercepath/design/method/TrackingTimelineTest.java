package dev.commercepath.design.method;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class TrackingTimelineTest {

    static TrackingEvent event(String id, String status, String time) {
        return new TrackingEvent(id, "ord-1", status, Instant.parse("2026-12-24T" + time + ":00Z"));
    }

    // region timeline-test
    @Test
    void anUpdateThatArrivesLateDoesNotMoveTheOrderBackwards() {
        TrackingTimeline timeline = new TrackingTimeline();

        timeline.apply(event("ev-1", "SHIPPED", "06:00"));
        timeline.apply(event("ev-3", "DELIVERED", "14:00"));
        timeline.apply(event("ev-2", "OUT_FOR_DELIVERY", "09:00"));   // sent earlier, arrived last

        assertThat(timeline.latest()).map(TrackingEvent::status).hasValue("DELIVERED");
        assertThat(timeline.history()).extracting(TrackingEvent::status)
                .containsExactly("SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED");
    }

    @Test
    void aResentUpdateIsRecordedOnce() {
        TrackingTimeline timeline = new TrackingTimeline();

        assertThat(timeline.apply(event("ev-1", "SHIPPED", "06:00"))).isTrue();
        assertThat(timeline.apply(event("ev-1", "SHIPPED", "06:00"))).isFalse();   // the courier sent it again

        assertThat(timeline.history()).hasSize(1);
    }
    // endregion timeline-test
}
