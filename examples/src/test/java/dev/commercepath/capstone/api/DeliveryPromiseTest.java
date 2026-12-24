package dev.commercepath.capstone.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.capstone.api.DeliveryPromise.Rules;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeliveryPromiseTest {

    // region shop-rules
    /** 14:00 cut-off; one working day to metro cities, three elsewhere. */
    static final Rules RULES = new Rules(LocalTime.of(14, 0),
            Map.of("metro", 1, "rest-of-india", 3),
            Set.of(LocalDate.of(2027, 1, 26)));   // Republic Day
    // endregion shop-rules

    /** A moment written in India time, as people say it. */
    static Instant india(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(DeliveryPromise.INDIA).toInstant();
    }

    static LocalDate promise(String orderedAt, String zone) {
        return DeliveryPromise.deliveredBy(india(orderedAt), zone, RULES);
    }

    // region promise-test
    @Test
    void beforeTheCutOffItLeavesTodayAfterItTomorrow() {
        // Thursday 24 December 2026
        assertThat(promise("2026-12-24T10:00", "metro")).isEqualTo("2026-12-25");
        assertThat(promise("2026-12-24T14:00", "metro")).isEqualTo("2026-12-26");
    }

    @Test
    void sundaysAreSkippedOnTheWayOutAndOnTheRoad() {
        // Saturday afternoon: leaves Monday, arrives Tuesday
        assertThat(promise("2026-12-26T15:00", "metro")).isEqualTo("2026-12-29");
        // Friday morning, three days: Saturday, Monday, Tuesday
        assertThat(promise("2027-01-01T09:00", "rest-of-india"))
                .isEqualTo("2027-01-05");
    }

    @Test
    void aHolidayCountsLikeASunday() {
        // Monday evening: Tuesday 26 January is a holiday, so it leaves Wednesday
        assertThat(promise("2027-01-25T16:00", "rest-of-india"))
                .isEqualTo("2027-01-30");
    }

    @Test
    void anUnknownZoneIsRefusedNotGuessed() {
        assertThatThrownBy(() -> promise("2026-12-24T10:00", "moon"))
                .hasMessage("the shop does not deliver to zone moon");
    }
    // endregion promise-test
}
