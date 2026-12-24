package dev.commercepath.commerce.cart;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stock set aside for one checkout until it is paid for, given up, or left too long. "Available" is what is on the
 * shelf less what is held, so two checkouts can never be promised the same pair.
 */
public final class StockHolds {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE stock (
                sku      text PRIMARY KEY,
                on_hand  integer NOT NULL CHECK (on_hand >= 0),
                reserved integer NOT NULL DEFAULT 0 CHECK (reserved >= 0),
                CHECK (reserved <= on_hand)
            );

            CREATE TABLE stock_holds (
                order_ref  text NOT NULL,
                sku        text NOT NULL REFERENCES stock,
                quantity   integer NOT NULL CHECK (quantity > 0),
                status     text NOT NULL DEFAULT 'HELD' CHECK (status IN ('HELD', 'SOLD', 'RELEASED')),
                expires_at timestamptz NOT NULL,
                PRIMARY KEY (order_ref, sku)
            );
            -- the sweeper looks only at holds still waiting
            CREATE INDEX stock_holds_due ON stock_holds (expires_at) WHERE status = 'HELD';
            """;
    // endregion schema

    /** The answer to a checkout asking for stock. */
    public sealed interface Reservation {

        /** Every line is set aside until {@code expiresAt}. */
        record Held(String orderRef, Instant expiresAt) implements Reservation {}

        /** Nothing was set aside, because this line could not be met in full. */
        record OutOfStock(String sku, int wanted, int available) implements Reservation {}
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public StockHolds(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    // region reserve
    /** Sets aside every line of one checkout, or none of them. Calling it again for the same order changes nothing. */
    public Reservation reserve(String orderRef, Map<String, Integer> lines, Instant now, Duration holdFor) {
        OffsetDateTime expiresAt = utc(now.plus(holdFor));
        return tx.execute(status -> {
            // the same SKU order in every checkout, so two checkouts never wait on each other in a circle
            for (Map.Entry<String, Integer> line : new TreeMap<>(lines).entrySet()) {
                String sku = line.getKey();
                int wanted = line.getValue();
                // a retry of the same order waits here for the first attempt, then inserts nothing
                int inserted = jdbc.update("""
                        INSERT INTO stock_holds (order_ref, sku, quantity, expires_at) VALUES (?, ?, ?, ?)
                        ON CONFLICT (order_ref, sku) DO NOTHING""", orderRef, sku, wanted, expiresAt);
                if (inserted == 0) {
                    status.setRollbackOnly();
                    return existing(orderRef);
                }
                // check and change in one statement: no other checkout can come between them
                int updated = jdbc.update("""
                        UPDATE stock SET reserved = reserved + ?
                        WHERE sku = ? AND on_hand - reserved >= ?""", wanted, sku, wanted);
                if (updated == 0) {
                    status.setRollbackOnly();
                    return new Reservation.OutOfStock(sku, wanted, available(sku));
                }
            }
            return new Reservation.Held(orderRef, expiresAt.toInstant());
        });
    }
    // endregion reserve

    private Reservation existing(String orderRef) {
        OffsetDateTime expiresAt = jdbc.queryForObject(
                "SELECT min(expires_at) FROM stock_holds WHERE order_ref = ?", OffsetDateTime.class, orderRef);
        return new Reservation.Held(orderRef, expiresAt.toInstant());
    }

    // region finish
    /** Payment went through: the held stock leaves the shelf. False if the hold was already released. */
    public boolean confirm(String orderRef) {
        return finish(orderRef, true);
    }

    /** The shopper gave up the checkout: the stock goes back on sale now, not when the hold runs out. */
    public boolean release(String orderRef) {
        return finish(orderRef, false);
    }

    private boolean finish(String orderRef, boolean sold) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            // only a hold still HELD moves on, so a confirm and a release cannot both happen to it
            List<Map<String, Object>> lines = jdbc.queryForList("""
                    UPDATE stock_holds SET status = ?
                    WHERE order_ref = ? AND status = 'HELD'
                    RETURNING sku, quantity""", sold ? "SOLD" : "RELEASED", orderRef);
            settle(lines, sold);
            return !lines.isEmpty();
        }));
    }

    /** Releases holds that have run out, a batch at a time. Returns how many it released. */
    public int expire(Instant now, int batch) {
        return tx.execute(status -> {
            // SKIP LOCKED passes over a hold that a confirm is changing right now; the next run looks again
            List<Map<String, Object>> lines = jdbc.queryForList("""
                    UPDATE stock_holds SET status = 'RELEASED'
                    WHERE (order_ref, sku) IN (
                        SELECT order_ref, sku FROM stock_holds
                        WHERE status = 'HELD' AND expires_at <= ?
                        ORDER BY expires_at
                        LIMIT ?
                        FOR UPDATE SKIP LOCKED)
                    RETURNING sku, quantity""", utc(now), batch);
            settle(lines, false);
            return lines.size();
        });
    }
    // endregion finish

    /** Sold stock leaves the shelf; released stock goes back on sale. SKUs in order, like everything else. */
    private void settle(List<Map<String, Object>> lines, boolean sold) {
        SortedMap<String, Integer> perSku = new TreeMap<>();
        lines.forEach(line -> perSku.merge((String) line.get("sku"), (Integer) line.get("quantity"), Integer::sum));
        perSku.forEach((sku, quantity) -> {
            if (sold) {
                jdbc.update("UPDATE stock SET on_hand = on_hand - ?, reserved = reserved - ? WHERE sku = ?",
                        quantity, quantity, sku);
            } else {
                jdbc.update("UPDATE stock SET reserved = reserved - ? WHERE sku = ?", quantity, sku);
            }
        });
    }

    public int available(String sku) {
        List<Integer> available = jdbc.queryForList("SELECT on_hand - reserved FROM stock WHERE sku = ?",
                Integer.class, sku);
        return available.isEmpty() ? 0 : available.getFirst();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
