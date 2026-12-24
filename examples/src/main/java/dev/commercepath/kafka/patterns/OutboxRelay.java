package dev.commercepath.kafka.patterns;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Copies unpublished outbox rows to Kafka, oldest first, and marks each one published after the broker has
 * acknowledged it. Run it on a schedule. The marks commit together when the batch ends, so if the relay dies
 * part-way through, every row it already sent in that batch is sent again on the next run: consumers must treat
 * a repeated event id as a duplicate.
 */
public final class OutboxRelay {

    public static final String EVENT_ID_HEADER = "event-id";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Producer<String, String> producer;
    private final String topic;

    public OutboxRelay(JdbcTemplate jdbc, TransactionTemplate tx, Producer<String, String> producer, String topic) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.producer = producer;
        this.topic = topic;
    }

    record Row(long id, UUID eventId, String orderId, String payload) {}

    // region relay
    /** Publishes up to {@code limit} rows and returns how many it published. */
    public int publishBatch(int limit) {
        Integer published = tx.execute(status -> {
            // One relay at a time: a second relay finds the lock taken and does nothing, so it cannot
            // publish a later event of an order while this one is still sending an earlier one.
            Boolean ours = jdbc.queryForObject("SELECT pg_try_advisory_xact_lock(hashtext('outbox-relay'))", Boolean.class);
            if (!Boolean.TRUE.equals(ours)) {
                return 0;
            }
            List<Row> rows = jdbc.query("""
                    SELECT id, event_id, order_id, payload FROM outbox
                    WHERE published_at IS NULL ORDER BY id LIMIT ?""",
                    (rs, n) -> new Row(rs.getLong("id"), rs.getObject("event_id", UUID.class),
                            rs.getString("order_id"), rs.getString("payload")),
                    limit);
            int sent = 0;
            for (Row row : rows) {
                if (!send(row)) {
                    break;   // stop here: a later row must not overtake this one
                }
                jdbc.update("UPDATE outbox SET published_at = now() WHERE id = ?", row.id());
                sent++;
            }
            return sent;
        });
        return published == null ? 0 : published;
    }

    private boolean send(Row row) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, row.orderId(), row.payload());
        record.headers().add(EVENT_ID_HEADER, row.eventId().toString().getBytes(StandardCharsets.UTF_8));
        try {
            producer.send(record).get();   // bounded by the producer's delivery.timeout.ms
            return true;
        } catch (ExecutionException e) {
            return false;   // left unpublished; the next run tries again
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
    // endregion relay
}
