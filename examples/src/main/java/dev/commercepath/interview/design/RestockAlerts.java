package dev.commercepath.interview.design;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The rule at the centre of the mock design round: when a size comes back into stock, who is told? The waiting
 * list and the time each customer was last told live in the database. This class only decides.
 */
public final class RestockAlerts {

    // region records
    /** A customer waiting for one product in one size, since they asked. */
    public record Waiting(String customerId, Instant since) {
    }

    /** A stock event: the size now has unitsNow units free to sell. */
    public record Restock(String eventId, String sku, String size, int unitsNow) {
    }

    /**
     * perUnit: alerts sent per unit, since most people told will not buy.
     * maxPerEvent: a cap, so one big delivery cannot flood the email provider.
     * quietFor: how long before the same customer can be told again.
     */
    public record Rules(int perUnit, int maxPerEvent, Duration quietFor) {
    }
    // endregion records

    private RestockAlerts() {
    }

    // region choose
    /**
     * The customers to tell, oldest request first. lastTold holds when each
     * customer was last told about this product and size. The caller saves
     * the new times in the same transaction as the outbox rows for the
     * messages, so a redelivered event finds everyone already told.
     */
    public static List<String> choose(Restock event, List<Waiting> waiting,
            Map<String, Instant> lastTold, Instant now, Rules rules) {
        if (event.unitsNow() <= 0) {
            return List.of();
        }
        long room = Math.min((long) event.unitsNow() * rules.perUnit(),
                rules.maxPerEvent());
        Instant toldBefore = now.minus(rules.quietFor());
        List<Waiting> oldestFirst = waiting.stream()
                .sorted(Comparator.comparing(Waiting::since))
                .toList();
        List<String> chosen = new ArrayList<>();
        for (Waiting w : oldestFirst) {
            if (chosen.size() == room) {
                break;
            }
            Instant told = lastTold.get(w.customerId());
            if (told == null || told.isBefore(toldBefore)) {
                chosen.add(w.customerId());
            }
        }
        return List.copyOf(chosen);
    }
    // endregion choose
}
