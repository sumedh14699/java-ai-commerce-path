package dev.commercepath.interview.design;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The heart of the mock design round, on PostgreSQL: when a size comes back into stock, who is told, and what
 * happens when Kafka delivers the same event twice or a message is never sent.
 */
public final class RestockAlerts {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE waiting (
                sku         text        NOT NULL,
                size        text        NOT NULL,
                customer_id text        NOT NULL,
                since       timestamptz NOT NULL,
                told_at     timestamptz,        -- null while still waiting
                PRIMARY KEY (sku, size, customer_id)
            );
            -- Only the customers still waiting, in the order they asked
            CREATE INDEX waiting_queue ON waiting (sku, size, since)
                WHERE told_at IS NULL;

            CREATE TABLE handled_events (event_id text PRIMARY KEY);

            CREATE TABLE outbox (
                id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                customer_id text        NOT NULL,
                sku         text        NOT NULL,
                size        text        NOT NULL,
                created_at  timestamptz NOT NULL,
                sent_at     timestamptz
            );
            """;
    // endregion schema

    // region records
    /** A stock event: the size now has unitsNow units free to sell. */
    public record Restock(String eventId, String sku, String size,
            int unitsNow) {
    }

    /**
     * perUnit: messages per unit back, since most people told will not buy.
     * maxPerEvent: a cap, so one big delivery cannot flood the provider.
     */
    public record Rules(int perUnit, int maxPerEvent) {
    }
    // endregion records

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Rules rules;

    public RestockAlerts(JdbcTemplate jdbc, TransactionTemplate tx,
            Rules rules) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.rules = rules;
    }

    // region ask
    /**
     * Asking twice keeps the customer's place. Asking again after being told
     * puts them back in the queue, at the end.
     */
    public void ask(String customerId, String sku, String size, Instant now) {
        jdbc.update("""
                INSERT INTO waiting (sku, size, customer_id, since)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (sku, size, customer_id) DO UPDATE
                    SET since = EXCLUDED.since, told_at = NULL
                    WHERE waiting.told_at IS NOT NULL""",
                sku, size, customerId, Timestamp.from(now));
    }
    // endregion ask

    // region handle
    /** The customers told, oldest request first. */
    public List<String> handle(Restock event, Instant now) {
        return tx.execute(status -> {
            // Same transaction as the rest: a redelivered event stops here
            int firstTime = jdbc.update("""
                    INSERT INTO handled_events VALUES (?)
                    ON CONFLICT DO NOTHING""", event.eventId());
            if (firstTime == 0 || event.unitsNow() <= 0) {
                return List.of();
            }
            long room = Math.min((long) event.unitsNow() * rules.perUnit(),
                    rules.maxPerEvent());
            List<String> next = jdbc.queryForList("""
                    SELECT customer_id FROM waiting
                    WHERE sku = ? AND size = ? AND told_at IS NULL
                    ORDER BY since, customer_id
                    LIMIT ?
                    FOR UPDATE""",
                    String.class, event.sku(), event.size(), room);
            Timestamp at = Timestamp.from(now);
            for (String customerId : next) {
                jdbc.update("""
                        UPDATE waiting SET told_at = ?
                        WHERE sku = ? AND size = ? AND customer_id = ?""",
                        at, event.sku(), event.size(), customerId);
                jdbc.update("""
                        INSERT INTO outbox (customer_id, sku, size, created_at)
                        VALUES (?, ?, ?, ?)""",
                        customerId, event.sku(), event.size(), at);
            }
            return next;
        });
    }
    // endregion handle

    // region drop-stale
    /**
     * Drops messages still unsent after maxAge: by then the size has likely
     * sold out again. Their customers go back to their old place in the queue.
     */
    public int dropStale(Instant now, Duration maxAge) {
        return jdbc.update("""
                WITH dropped AS (
                    DELETE FROM outbox
                    WHERE sent_at IS NULL AND created_at < ?
                    RETURNING customer_id, sku, size)
                UPDATE waiting w SET told_at = NULL
                FROM dropped d
                WHERE w.sku = d.sku AND w.size = d.size
                  AND w.customer_id = d.customer_id""",
                Timestamp.from(now.minus(maxAge)));
    }
    // endregion drop-stale
}
