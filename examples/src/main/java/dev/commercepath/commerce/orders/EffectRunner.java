package dev.commercepath.commerce.orders;

import dev.commercepath.commerce.orders.OrderMachine.Event;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Does the work the order book saved and reports the answers back to it. With the
 * order book this is the checkout saga: each step is its own local transaction, and a
 * step that cannot be undone by a rollback is undone by a compensating step.
 */
public final class EffectRunner {

    // region ports
    /** Each call may be repeated after a crash, so each must be safe to repeat. */
    public interface Stock {
        /** False if the hold was already released, so the stock may be gone. */
        boolean confirm(String orderRef);

        void release(String orderRef);

        /** Puts back what the order took: once, and only if it took something. */
        void returnToShelf(String orderRef);
    }

    /** The payment provider. A refund repeated with the same key is made once. */
    public interface Payments {
        void refund(String paymentRef, long amountPaise, String idempotencyKey);
    }
    // endregion ports

    private enum Kind { CONFIRM_STOCK, RELEASE_STOCK, RETURN_STOCK, REFUND }

    private record Due(long id, String orderRef, Kind kind, String paymentRef, long amountPaise) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final OrderBook book;
    private final Stock stock;
    private final Payments payments;

    public EffectRunner(JdbcTemplate jdbc, TransactionTemplate tx, OrderBook book, Stock stock, Payments payments) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.book = book;
        this.stock = stock;
        this.payments = payments;
    }

    // region run
    /** Runs the oldest waiting effect of up to {@code limit} orders. */
    public int runDue(Instant now, int limit) {
        // each order's oldest effect: a later step never overtakes an earlier one
        List<Due> due = jdbc.query("""
                SELECT id, order_ref, kind, payment_ref, amount_paise FROM (
                    SELECT DISTINCT ON (order_ref) * FROM order_effects
                    WHERE done_at IS NULL ORDER BY order_ref, id
                ) oldest
                WHERE next_try_at IS NULL OR next_try_at <= ?
                ORDER BY id LIMIT ?""",
                (row, n) -> new Due(row.getLong(1), row.getString(2), Kind.valueOf(row.getString(3)),
                        row.getString(4), row.getLong(5)),
                utc(now), limit);
        int finished = 0;
        for (Due effect : due) {
            Optional<Event> answer;
            try {
                // no transaction is open: a slow provider holds no locks
                answer = call(effect);
            } catch (RuntimeException e) {
                tryLater(effect, now);
                continue;
            }
            if (finish(effect, answer, now)) {
                finished++;
            }
        }
        return finished;
    }

    private Optional<Event> call(Due effect) {
        return switch (effect.kind()) {
            case CONFIRM_STOCK -> Optional.of(stock.confirm(effect.orderRef())
                    ? new Event.StockConfirmed() : new Event.StockLost());
            case RELEASE_STOCK -> {
                stock.release(effect.orderRef());
                yield Optional.empty();
            }
            case RETURN_STOCK -> {
                stock.returnToShelf(effect.orderRef());
                yield Optional.empty();
            }
            case REFUND -> {
                // the effect's id is the key, so running it again refunds once
                payments.refund(effect.paymentRef(), effect.amountPaise(), "effect-" + effect.id());
                yield Optional.empty();
            }
        };
    }

    /** Marks it done and passes the answer on, once, even with two runners. */
    private boolean finish(Due effect, Optional<Event> answer, Instant now) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            int marked = jdbc.update("UPDATE order_effects SET done_at = ? WHERE id = ? AND done_at IS NULL",
                    utc(now), effect.id());
            if (marked == 0) {
                return false;
            }
            answer.ifPresent(event -> book.handle(effect.orderRef(), event, now));
            return true;
        }));
    }

    /** Waits 1, 2, 4 ... minutes, at most 64, before the next try. */
    private void tryLater(Due effect, Instant now) {
        jdbc.update("""
                UPDATE order_effects SET attempts = attempts + 1,
                    next_try_at = ?::timestamptz + make_interval(mins => 1 << least(attempts, 6))
                WHERE id = ?""", utc(now), effect.id());
    }
    // endregion run

    private static OffsetDateTime utc(Instant at) {
        return at.atOffset(ZoneOffset.UTC);
    }
}
