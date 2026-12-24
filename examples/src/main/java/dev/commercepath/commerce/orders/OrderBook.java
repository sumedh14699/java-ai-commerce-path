package dev.commercepath.commerce.orders;

import dev.commercepath.commerce.orders.OrderMachine.Decision;
import dev.commercepath.commerce.orders.OrderMachine.Effect;
import dev.commercepath.commerce.orders.OrderMachine.Event;
import dev.commercepath.commerce.orders.OrderMachine.Order;
import dev.commercepath.commerce.orders.OrderMachine.Status;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orders in PostgreSQL. Each event is handled in one transaction: lock the order, ask
 * the machine, then save the new status, a line of history and the effects to do.
 * Nothing here calls another system, so a rollback never leaves a refund behind.
 */
public final class OrderBook {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE orders (
                ref            text PRIMARY KEY,
                status         text NOT NULL,
                total_paise    bigint NOT NULL CHECK (total_paise > 0),
                payment_ref    text,
                refunded_paise bigint NOT NULL DEFAULT 0,
                CONSTRAINT refund_within_payment CHECK (refunded_paise BETWEEN 0 AND total_paise)
            );

            -- every payment the provider reported, so a repeated report is noticed
            CREATE TABLE payments (
                payment_ref  text PRIMARY KEY,
                order_ref    text NOT NULL REFERENCES orders,
                amount_paise bigint NOT NULL
            );

            -- every change, and every refused event, with what caused it
            CREATE TABLE order_history (
                id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                order_ref   text NOT NULL REFERENCES orders,
                event       text NOT NULL,
                from_status text NOT NULL,
                to_status   text NOT NULL,
                note        text,
                at          timestamptz NOT NULL
            );

            -- work for other systems, saved with the change: an outbox
            CREATE TABLE order_effects (
                id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                order_ref    text NOT NULL REFERENCES orders,
                kind         text NOT NULL,
                payment_ref  text,
                amount_paise bigint,
                attempts     integer NOT NULL DEFAULT 0,
                next_try_at  timestamptz,
                done_at      timestamptz
            );

            CREATE TABLE refunds (
                order_ref    text NOT NULL REFERENCES orders,
                refund_key   text NOT NULL,
                amount_paise bigint NOT NULL CHECK (amount_paise > 0),
                PRIMARY KEY (order_ref, refund_key)
            );
            """;
    // endregion schema

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public OrderBook(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    public void place(String ref, long totalPaise) {
        jdbc.update("INSERT INTO orders (ref, status, total_paise) VALUES (?, ?, ?)",
                ref, Status.AWAITING_PAYMENT.name(), totalPaise);
    }

    // region handle
    public Decision handle(String ref, Event event, Instant at) {
        return tx.execute(status -> {
            // FOR UPDATE: events for one order take turns, each seeing the last
            Order order = jdbc.queryForObject("""
                    SELECT ref, status, total_paise, payment_ref, refunded_paise
                    FROM orders WHERE ref = ? FOR UPDATE""", OrderBook::order, ref);
            if (event instanceof Event.PaymentSucceeded paid && !firstReport(ref, paid)) {
                return new Decision.Ignore("payment " + paid.paymentRef() + " was reported before");
            }
            Decision decision = OrderMachine.decide(order, event);
            switch (decision) {
                case Decision.Move move -> {
                    String paymentRef = event instanceof Event.PaymentSucceeded paid
                            ? paid.paymentRef() : order.paymentRef();
                    jdbc.update("UPDATE orders SET status = ?, payment_ref = ? WHERE ref = ?",
                            move.to().name(), paymentRef, ref);
                    history(order, event, move.to(), null, at);
                    save(ref, paymentRef, move.effects());
                }
                case Decision.Stay stay -> save(ref, order.paymentRef(), stay.effects());
                case Decision.Refuse refuse -> history(order, event, order.status(), refuse.why(), at);
                case Decision.Ignore ignore -> { }
            }
            return decision;
        });
    }

    /** False when the provider has reported this payment before. */
    private boolean firstReport(String ref, Event.PaymentSucceeded paid) {
        return jdbc.update("""
                INSERT INTO payments (payment_ref, order_ref, amount_paise) VALUES (?, ?, ?)
                ON CONFLICT (payment_ref) DO NOTHING""", paid.paymentRef(), ref, paid.amountPaise()) == 1;
    }

    private void save(String ref, String orderPayment, List<Effect> effects) {
        for (Effect effect : effects) {
            switch (effect) {
                case Effect.Refund refund -> {
                    effect(ref, "REFUND", refund.paymentRef(), refund.amountPaise());
                    // a refund of the order's own payment counts against it
                    if (refund.paymentRef().equals(orderPayment)) {
                        jdbc.update("UPDATE orders SET refunded_paise = refunded_paise + ? WHERE ref = ?",
                                refund.amountPaise(), ref);
                    }
                }
                case Effect.ConfirmStock confirm -> effect(ref, "CONFIRM_STOCK", null, null);
                case Effect.ReleaseStock release -> effect(ref, "RELEASE_STOCK", null, null);
                case Effect.ReturnStockToShelf back -> effect(ref, "RETURN_STOCK", null, null);
            }
        }
    }
    // endregion handle

    private void effect(String ref, String kind, String paymentRef, Long amountPaise) {
        jdbc.update("INSERT INTO order_effects (order_ref, kind, payment_ref, amount_paise) VALUES (?, ?, ?, ?)",
                ref, kind, paymentRef, amountPaise);
    }

    private void history(Order order, Event event, Status to, String note, Instant at) {
        jdbc.update("""
                INSERT INTO order_history (order_ref, event, from_status, to_status, note, at)
                VALUES (?, ?, ?, ?, ?, ?)""",
                order.ref(), event.toString(), order.status().name(), to.name(), note, utc(at));
    }

    // region refund
    /** The answer to a request for a partial refund. */
    public sealed interface RefundAnswer {
        record Refunded(long amountPaise) implements RefundAnswer {}

        /** The same key and amount as before: a retry, refunded once. */
        record AlreadyRefunded(long amountPaise) implements RefundAnswer {}

        /** The same key with another amount: a bug in the caller. */
        record KeyClash(long earlierAmountPaise) implements RefundAnswer {}

        /** More than is left to refund, which is zero for an order not paid. */
        record TooMuch(long refundablePaise) implements RefundAnswer {}
    }

    /** A partial refund, such as for one returned item. */
    public RefundAnswer refund(String ref, String refundKey, long amountPaise) {
        return tx.execute(status -> {
            int inserted = jdbc.update("""
                    INSERT INTO refunds (order_ref, refund_key, amount_paise) VALUES (?, ?, ?)
                    ON CONFLICT (order_ref, refund_key) DO NOTHING""", ref, refundKey, amountPaise);
            if (inserted == 0) {
                long earlier = jdbc.queryForObject(
                        "SELECT amount_paise FROM refunds WHERE order_ref = ? AND refund_key = ?",
                        Long.class, ref, refundKey);
                return earlier == amountPaise
                        ? new RefundAnswer.AlreadyRefunded(earlier) : new RefundAnswer.KeyClash(earlier);
            }
            // like the stock row: one counter, checked and changed at once
            int counted = jdbc.update("""
                    UPDATE orders SET refunded_paise = refunded_paise + ?
                    WHERE ref = ? AND payment_ref IS NOT NULL
                      AND refunded_paise + ? <= total_paise""", amountPaise, ref, amountPaise);
            if (counted == 0) {
                status.setRollbackOnly();
                return new RefundAnswer.TooMuch(refundable(ref));
            }
            jdbc.update("""
                    INSERT INTO order_effects (order_ref, kind, payment_ref, amount_paise)
                    SELECT ref, 'REFUND', payment_ref, ? FROM orders WHERE ref = ?""", amountPaise, ref);
            return new RefundAnswer.Refunded(amountPaise);
        });
    }
    // endregion refund

    private long refundable(String ref) {
        return jdbc.queryForObject("""
                SELECT CASE WHEN payment_ref IS NULL THEN 0 ELSE total_paise - refunded_paise END
                FROM orders WHERE ref = ?""", Long.class, ref);
    }

    public Order find(String ref) {
        return jdbc.queryForObject("""
                SELECT ref, status, total_paise, payment_ref, refunded_paise
                FROM orders WHERE ref = ?""", OrderBook::order, ref);
    }

    private static Order order(java.sql.ResultSet row, int n) throws java.sql.SQLException {
        return new Order(row.getString(1), Status.valueOf(row.getString(2)), row.getLong(3),
                row.getString(4), row.getLong(5));
    }

    private static OffsetDateTime utc(Instant at) {
        return at.atOffset(ZoneOffset.UTC);
    }
}
