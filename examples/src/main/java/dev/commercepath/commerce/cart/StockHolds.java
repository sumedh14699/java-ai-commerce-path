package dev.commercepath.commerce.cart;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stock set aside for one checkout until it is paid for, given up, or left too long. "Available" is what is on the
 * shelf less what is held, so two checkouts are never promised the same pair. A hold belongs to the whole order:
 * all its lines are sold together or released together.
 */
public final class StockHolds {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE stock (
                sku      text PRIMARY KEY,
                on_hand  integer NOT NULL CHECK (on_hand >= 0),
                reserved integer NOT NULL DEFAULT 0 CHECK (reserved >= 0),
                CONSTRAINT held_within_shelf CHECK (reserved <= on_hand)
            );

            -- one row per checkout: the status belongs to the order, not to a line
            CREATE TABLE stock_holds (
                order_ref  text PRIMARY KEY,
                status     text NOT NULL DEFAULT 'HELD' CHECK (status IN ('HELD', 'SOLD', 'RELEASED')),
                expires_at timestamptz NOT NULL
            );
            -- the sweeper looks only at holds still waiting
            CREATE INDEX stock_holds_due ON stock_holds (expires_at) WHERE status = 'HELD';

            CREATE TABLE stock_hold_lines (
                order_ref text NOT NULL REFERENCES stock_holds,
                sku       text NOT NULL REFERENCES stock,
                quantity  integer NOT NULL CHECK (quantity > 0),
                PRIMARY KEY (order_ref, sku)
            );
            """;
    // endregion schema

    // region answers
    public enum Status { HELD, SOLD, RELEASED }

    /** The answer to a checkout asking for stock. */
    public sealed interface Reservation {

        /** Every line is set aside until {@code expiresAt}. */
        record Held(String orderRef, Instant expiresAt) implements Reservation {}

        /** Nothing was set aside, because this line could not be met in full. */
        record OutOfStock(String sku, int wanted, int available) implements Reservation {}

        /** Already sold or released. A new attempt needs a new order reference. */
        record Finished(String orderRef, Status status) implements Reservation {}

        /** The order already holds other lines: a caller bug, not a shortage. */
        record OtherLines(String orderRef, Map<String, Integer> held) implements Reservation {}
    }
    // endregion answers

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public StockHolds(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    // region reserve
    /**
     * Sets aside every line of one checkout, or none of them. Calling it again for
     * the same order changes nothing.
     */
    public Reservation reserve(String orderRef, Map<String, Integer> lines, Instant now, Duration holdFor) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException(orderRef + ": a checkout needs at least one line");
        }
        OffsetDateTime expiresAt = utc(now.plus(holdFor));
        return tx.execute(status -> {
            // a retry of the same order waits here for the first attempt to finish,
            // then inserts nothing
            int inserted = jdbc.update("""
                    INSERT INTO stock_holds (order_ref, expires_at) VALUES (?, ?)
                    ON CONFLICT (order_ref) DO NOTHING""", orderRef, expiresAt);
            if (inserted == 0) {
                return earlier(orderRef, lines);
            }
            // the same SKU order in every checkout,
            // so two checkouts never wait on each other in a circle
            for (Map.Entry<String, Integer> line : new TreeMap<>(lines).entrySet()) {
                String sku = line.getKey();
                int wanted = line.getValue();
                // one statement checks and changes, so no checkout gets in between
                int updated = jdbc.update("""
                        UPDATE stock SET reserved = reserved + ?
                        WHERE sku = ? AND on_hand - reserved >= ?""", wanted, sku, wanted);
                if (updated == 0) {
                    // undoes the held lines and the order row, for a clean retry
                    status.setRollbackOnly();
                    return new Reservation.OutOfStock(sku, wanted, available(sku));
                }
                jdbc.update("INSERT INTO stock_hold_lines (order_ref, sku, quantity) VALUES (?, ?, ?)",
                        orderRef, sku, wanted);
            }
            return new Reservation.Held(orderRef, expiresAt.toInstant());
        });
    }

    /**
     * What an earlier attempt for this order left. Only a hold still waiting, for
     * these same lines, is "held".
     */
    private Reservation earlier(String orderRef, Map<String, Integer> lines) {
        Reservation.Held hold = jdbc.queryForObject("SELECT expires_at FROM stock_holds WHERE order_ref = ?",
                (row, n) -> new Reservation.Held(orderRef, row.getObject(1, OffsetDateTime.class).toInstant()),
                orderRef);
        Status status = Status.valueOf(jdbc.queryForObject(
                "SELECT status FROM stock_holds WHERE order_ref = ?", String.class, orderRef));
        if (status != Status.HELD) {
            return new Reservation.Finished(orderRef, status);
        }
        SortedMap<String, Integer> held = linesOf(orderRef);
        return held.equals(new TreeMap<>(lines)) ? hold : new Reservation.OtherLines(orderRef, held);
    }
    // endregion reserve

    // region finish
    /**
     * Payment went through: the held stock leaves the shelf. Returns the order's
     * status afterwards, so a repeated payment event sees SOLD again, and a payment
     * that came too late sees RELEASED.
     */
    public Status confirm(String orderRef) {
        return finish(orderRef, Status.SOLD);
    }

    /**
     * The shopper gave up the checkout: the stock goes back on sale now, not when
     * the hold runs out.
     */
    public Status release(String orderRef) {
        return finish(orderRef, Status.RELEASED);
    }

    private Status finish(String orderRef, Status outcome) {
        return tx.execute(status -> {
            // only a hold still HELD moves on, so a confirm and a release
            // can never both happen to one order
            int changed = jdbc.update("UPDATE stock_holds SET status = ? WHERE order_ref = ? AND status = 'HELD'",
                    outcome.name(), orderRef);
            if (changed == 1) {
                settle(linesOf(orderRef), outcome == Status.SOLD);
                return outcome;
            }
            List<String> current = jdbc.queryForList("SELECT status FROM stock_holds WHERE order_ref = ?",
                    String.class, orderRef);
            if (current.isEmpty()) {
                throw new IllegalArgumentException("no hold for order " + orderRef);
            }
            return Status.valueOf(current.getFirst());
        });
    }

    /**
     * Releases orders whose hold has run out, a batch of orders at a time. Returns
     * how many it released.
     */
    public int expire(Instant now, int batch) {
        return tx.execute(status -> {
            // SKIP LOCKED passes over an order a confirm is changing right now;
            // the next run looks again.
            // MATERIALIZED: the batch is chosen on its own, before the update.
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    WITH due AS MATERIALIZED (
                        SELECT order_ref FROM stock_holds
                        WHERE status = 'HELD' AND expires_at <= ?
                        ORDER BY expires_at
                        LIMIT ?
                        FOR UPDATE SKIP LOCKED
                    ), released AS (
                        UPDATE stock_holds h SET status = 'RELEASED'
                        FROM due WHERE h.order_ref = due.order_ref
                        RETURNING h.order_ref
                    )
                    SELECT r.order_ref, l.sku, l.quantity
                    FROM released r JOIN stock_hold_lines l ON l.order_ref = r.order_ref""", utc(now), batch);
            SortedMap<String, Integer> perSku = new TreeMap<>();
            Set<String> orders = new HashSet<>();
            for (Map<String, Object> row : rows) {
                orders.add((String) row.get("order_ref"));
                perSku.merge((String) row.get("sku"), (Integer) row.get("quantity"), Integer::sum);
            }
            settle(perSku, false);
            return orders.size();
        });
    }

    /**
     * Sold stock leaves the shelf; released stock goes back on sale.
     * A sorted map, so SKUs are locked in the same order as in reserve.
     */
    private void settle(SortedMap<String, Integer> perSku, boolean sold) {
        perSku.forEach((sku, quantity) -> {
            if (sold) {
                jdbc.update("UPDATE stock SET on_hand = on_hand - ?, reserved = reserved - ? WHERE sku = ?",
                        quantity, quantity, sku);
            } else {
                jdbc.update("UPDATE stock SET reserved = reserved - ? WHERE sku = ?", quantity, sku);
            }
        });
    }
    // endregion finish

    private SortedMap<String, Integer> linesOf(String orderRef) {
        SortedMap<String, Integer> lines = new TreeMap<>();
        jdbc.query("SELECT sku, quantity FROM stock_hold_lines WHERE order_ref = ?", row -> {
            lines.put(row.getString("sku"), row.getInt("quantity"));
        }, orderRef);
        return lines;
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
