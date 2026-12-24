package dev.commercepath.kafka.patterns;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Saves an order and, in the same database transaction, the event that announces it. A separate relay publishes
 * the event later. This is the transactional outbox pattern.
 */
public final class OrderPlacement {

    public static final String SCHEMA = """
            CREATE TABLE orders (
                id          text PRIMARY KEY,
                customer_id text NOT NULL,
                total_paise bigint NOT NULL
            );
            CREATE TABLE outbox (
                id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                event_id     uuid NOT NULL UNIQUE,
                order_id     text NOT NULL,
                type         text NOT NULL,
                payload      text NOT NULL,
                published_at timestamptz
            );
            CREATE INDEX outbox_unpublished ON outbox (id) WHERE published_at IS NULL;
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public OrderPlacement(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    // region place
    /** Both rows commit together or not at all. Returns the id the event will carry, for every delivery of it. */
    public UUID place(String orderId, String customerId, long totalPaise) {
        UUID eventId = UUID.randomUUID();
        String payload = JsonMapper.shared().writeValueAsString(new OrderPlaced(orderId, customerId, totalPaise));
        tx.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO orders (id, customer_id, total_paise) VALUES (?, ?, ?)",
                    orderId, customerId, totalPaise);
            jdbc.update("INSERT INTO outbox (event_id, order_id, type, payload) VALUES (?, ?, 'OrderPlaced', ?)",
                    eventId, orderId, payload);
        });
        return eventId;
    }
    // endregion place
}
