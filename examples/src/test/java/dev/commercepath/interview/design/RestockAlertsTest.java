package dev.commercepath.interview.design;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.interview.design.RestockAlerts.Restock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class RestockAlertsTest {

    static final Instant NOW = Instant.parse("2026-12-25T04:30:00Z");   // 10:00 in India

    final RestockAlerts alerts = AlertsDb.freshAlerts();

    /** W1 to W50 asked for one size, one minute apart, W1 first, three days ago, in reverse order. */
    @BeforeEach
    void fiftyCustomersAreWaiting() {
        for (int i = 50; i >= 1; i--) {
            alerts.ask("W" + i, "TR2-BLK", "9", NOW.minus(Duration.ofDays(3)).plusSeconds(60L * i));
        }
    }

    static Restock restock(String eventId, int units) {
        return new Restock(eventId, "TR2-BLK", "9", units);
    }

    // region rule-test
    @Test
    void twoPairsBackTellsTheSixWhoAskedFirst() {
        assertThat(alerts.handle(restock("E-1", 2), NOW))
                .containsExactly("W1", "W2", "W3", "W4", "W5", "W6");
        assertThat(AlertsDb.outbox()).hasSize(6);
    }

    @Test
    void aRedeliveredEventTellsNobody() {
        alerts.handle(restock("E-1", 2), NOW);

        // Kafka delivers E-1 again a minute later
        assertThat(alerts.handle(restock("E-1", 2), NOW.plusSeconds(60)))
                .isEmpty();
        assertThat(AlertsDb.outbox()).hasSize(6);
    }

    @Test
    void eachCustomerIsToldOnceAndTheNextRestockMovesDownTheQueue() {
        alerts.handle(restock("E-1", 2), NOW);

        Instant tomorrow = NOW.plus(Duration.ofDays(1));
        assertThat(alerts.handle(restock("E-2", 1), tomorrow))
                .containsExactly("W7", "W8", "W9");
    }

    @Test
    void aMessageNeverSentPutsTheCustomerBackInTheirPlace() {
        alerts.handle(restock("E-1", 1), NOW);        // W1, W2, W3
        Instant later = NOW.plus(Duration.ofHours(3));

        // The provider was down: the messages are too old to send now
        assertThat(alerts.dropStale(later, Duration.ofHours(2))).isEqualTo(3);

        assertThat(alerts.handle(restock("E-2", 1), later))
                .containsExactly("W1", "W2", "W3");
    }
    // endregion rule-test

    // region queue-test
    @Test
    void askingTwiceKeepsYourPlaceAndAskingAfterBeingToldRejoinsAtTheEnd() {
        alerts.ask("W1", "TR2-BLK", "9", NOW);        // a retry: W1 stays first
        alerts.handle(restock("E-1", 1), NOW);        // W1, W2, W3 told

        alerts.ask("W1", "TR2-BLK", "9", NOW.plusSeconds(60));   // missed it

        assertThat(alerts.handle(restock("E-2", 16), NOW.plusSeconds(120)))
                .hasSize(48)
                .startsWith("W4")
                .endsWith("W1");
    }

    @Test
    void aBigDeliveryIsCappedAndAnEmptyOneTellsNobody() {
        for (int i = 51; i <= 600; i++) {
            alerts.ask("W" + i, "TR2-BLK", "9", NOW.minusSeconds(600 - i));
        }

        assertThat(alerts.handle(restock("E-3", 0), NOW)).isEmpty();
        assertThat(alerts.handle(restock("E-4", 1_000), NOW)).hasSize(500);
    }
    // endregion queue-test
}
