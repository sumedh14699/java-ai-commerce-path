package dev.commercepath.kafka.patterns;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** One point for every ₹100, at most once per event however many times the event is delivered. */
public final class IdempotentPointsLedger implements PointsLedger {

    public static final String SCHEMA = """
            CREATE TABLE processed_events (
                event_id     uuid PRIMARY KEY,
                processed_at timestamptz NOT NULL DEFAULT now()
            );
            CREATE TABLE loyalty_points (
                customer_id text PRIMARY KEY,
                points      bigint NOT NULL
            );
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public IdempotentPointsLedger(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    // region award
    @Override
    public boolean award(String eventId, OrderPlaced event) {
        Boolean awarded = tx.execute(status -> {
            // The primary key decides. A second delivery, even one running at the same moment on another
            // consumer, inserts nothing here and so changes nothing below.
            int firstTime = jdbc.update("INSERT INTO processed_events (event_id) VALUES (?) ON CONFLICT DO NOTHING",
                    UUID.fromString(eventId));
            if (firstTime == 0) {
                return false;
            }
            jdbc.update("""
                    INSERT INTO loyalty_points (customer_id, points) VALUES (?, ?)
                    ON CONFLICT (customer_id) DO UPDATE SET points = loyalty_points.points + EXCLUDED.points""",
                    event.customerId(), event.totalPaise() / 10_000);
            return true;
        });
        return Boolean.TRUE.equals(awarded);
    }
    // endregion award
}
