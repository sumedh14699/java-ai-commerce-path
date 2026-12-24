package dev.commercepath.capstone.api;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.Calendar;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

/** Date mistakes that make the shop promise the wrong day. */
class CapstoneApiPitfallsTest {

    // region server-zone
    /** The same cut-off rule, read in the server's zone, UTC here. */
    static LocalDate metroPromiseInServerZone(Instant orderedAt) {
        ZonedDateTime local = orderedAt.atZone(ZoneOffset.UTC);
        LocalDate dispatch = local.toLocalTime().isBefore(LocalTime.of(14, 0))
                ? local.toLocalDate()
                : local.toLocalDate().plusDays(1);
        return dispatch.plusDays(1);
    }

    @Test
    void aCutOffReadInUtcPromisesADayTooEarly() {
        Instant ordered = Instant.parse("2026-12-24T09:00:00Z"); // 14:30 in India

        assertThat(metroPromiseInServerZone(ordered)).isEqualTo("2026-12-25");
        assertThat(DeliveryPromise.deliveredBy(ordered, "metro",
                DeliveryPromiseTest.RULES)).isEqualTo("2026-12-26");
    }
    // endregion server-zone

    // region server-today
    @Test
    void justAfterMidnightInIndiaItIsStillYesterdayInUtc() {
        Instant ordered = Instant.parse("2026-12-24T19:00:00Z"); // Fri 00:30, India

        LocalDate utcToday = LocalDate.now(Clock.fixed(ordered, ZoneOffset.UTC));
        LocalDate indiaToday = LocalDate.now(
                Clock.fixed(ordered, DeliveryPromise.INDIA));

        // The model is told today is Thursday, so "tomorrow" becomes Friday
        assertThat(Calendar.nextSevenDays(utcToday)).startsWith("Thu 2026-12-24");
        assertThat(Calendar.nextSevenDays(indiaToday)).startsWith("Fri 2026-12-25");
    }
    // endregion server-today
}
