package dev.commercepath.interview.design;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.interview.design.RestockAlerts.Restock;
import dev.commercepath.interview.design.RestockAlerts.Rules;
import dev.commercepath.interview.design.RestockAlerts.Waiting;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RestockAlertsTest {

    static final Instant NOW = Instant.parse("2026-12-25T04:30:00Z");   // 10:00 in India
    static final Rules RULES = new Rules(3, 500, Duration.ofHours(24));

    /** Customers W1, W2, ... who asked one minute apart, W1 first. */
    static List<Waiting> waiting(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> new Waiting("W" + i, NOW.minus(Duration.ofDays(3)).plusSeconds(60L * i)))
                .toList();
    }

    // region rule-test
    /** With RULES: 3 alerts per unit, at most 500, nobody told twice a day. */
    static List<String> choose(Restock event, List<Waiting> waiting,
            Map<String, Instant> lastTold, Instant now) {
        return RestockAlerts.choose(event, waiting, lastTold, now, RULES);
    }

    @Test
    void twoPairsBackTellsTheSixWhoAskedFirst() {
        Restock twoPairs = new Restock("E-1", "TR2-BLK", "9", 2);

        assertThat(choose(twoPairs, waiting(500).reversed(), Map.of(), NOW))
                .containsExactly("W1", "W2", "W3", "W4", "W5", "W6");
    }

    @Test
    void aRedeliveredEventFindsEveryoneAlreadyTold() {
        Restock twoPairs = new Restock("E-1", "TR2-BLK", "9", 2);
        Map<String, Instant> lastTold = new HashMap<>();
        List<String> first = choose(twoPairs, waiting(500), lastTold, NOW);
        first.forEach(id -> lastTold.put(id, NOW));   // saved with the outbox

        // Kafka delivers E-1 again a minute later: the next six, not the same
        Instant later = NOW.plusSeconds(60);
        List<String> again = choose(twoPairs, waiting(500), lastTold, later);

        assertThat(again).doesNotContainAnyElementsOf(first);
        assertThat(again)
                .containsExactly("W7", "W8", "W9", "W10", "W11", "W12");
    }

    @Test
    void someoneToldYesterdayIsToldAgainButNotSomeoneToldAnHourAgo() {
        Map<String, Instant> lastTold = Map.of(
                "W1", NOW.minus(Duration.ofHours(25)),
                "W2", NOW.minus(Duration.ofHours(1)));
        Restock onePair = new Restock("E-2", "TR2-BLK", "9", 1);

        assertThat(choose(onePair, waiting(10), lastTold, NOW))
                .containsExactly("W1", "W3", "W4");
    }

    @Test
    void aBigDeliveryIsCappedAndAnEmptyOneTellsNobody() {
        Restock thousand = new Restock("E-3", "TR2-BLK", "9", 1_000);
        Restock none = new Restock("E-4", "TR2-BLK", "9", 0);

        assertThat(choose(thousand, waiting(5_000), Map.of(), NOW)).hasSize(500);
        assertThat(choose(none, waiting(10), Map.of(), NOW)).isEmpty();
    }
    // endregion rule-test
}
