package dev.commercepath.kafka.patterns;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.dao.QueryTimeoutException;

/** A ledger for listener tests: records every attempt, and keeps failing for the orders it is told to. */
final class RecordingLedger implements PointsLedger {

    final Set<String> failing = ConcurrentHashMap.newKeySet();
    final List<String> attempts = new CopyOnWriteArrayList<>();
    final List<String> awarded = new CopyOnWriteArrayList<>();

    @Override
    public boolean award(String eventId, OrderPlaced event) {
        attempts.add(event.orderId());
        if (failing.contains(event.orderId())) {
            throw new QueryTimeoutException("points database timed out");
        }
        awarded.add(event.orderId());
        return true;
    }

    long attemptsFor(String orderId) {
        return attempts.stream().filter(orderId::equals).count();
    }
}
