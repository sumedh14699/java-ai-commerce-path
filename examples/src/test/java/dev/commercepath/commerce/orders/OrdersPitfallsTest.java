package dev.commercepath.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.orders.OrderMachine.Event;
import dev.commercepath.commerce.orders.OrderMachine.Status;
import dev.commercepath.commerce.orders.OrdersDb.FakePayments;
import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class OrdersPitfallsTest {

    static final Instant NOON = OrderBookTest.NOON;
    static final long TOTAL = OrderBookTest.TOTAL;

    // region refund-inside
    @Test
    void aRefundCalledInsideTheTransactionSurvivesItsRollback() {
        OrderBook book = OrdersDb.emptyBook();
        JdbcTemplate jdbc = OrdersDb.jdbc();
        FakePayments payments = new FakePayments();
        book.place("O-1", TOTAL);
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);

        assertThatThrownBy(() -> OrdersDb.tx().executeWithoutResult(status -> {
            jdbc.update("UPDATE orders SET status = 'CANCELLED' WHERE ref = 'O-1'");
            payments.refund("pay_1", TOTAL, "cancel-O-1");
            // a later step of the same transaction fails: here, a missing time
            jdbc.update("""
                    INSERT INTO order_history (order_ref, event, from_status, to_status, at)
                    VALUES ('O-1', 'cancel', 'PAID', 'CANCELLED', NULL)""");
        })).isInstanceOf(DataIntegrityViolationException.class);

        // the money went back, but the shop still thinks the order is paid
        assertThat(payments.refunds).containsExactly("pay_1 349900");
        assertThat(book.find("O-1").status()).isEqualTo(Status.PAID);
    }
    // endregion refund-inside

    // region refund-sum
    @Test
    void checkingASumThenInsertingLetsTwoRefundsPassTheLimit() throws Exception {
        OrderBook book = OrdersDb.emptyBook();
        JdbcTemplate jdbc = OrdersDb.jdbc();
        book.place("O-1", TOTAL);
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);
        CyclicBarrier bothHaveRead = new CyclicBarrier(2);

        Callable<Boolean> refund2000 = () -> OrdersDb.tx().execute(status -> {
            Long refunded = jdbc.queryForObject(
                    "SELECT coalesce(sum(amount_paise), 0) FROM refunds WHERE order_ref = 'O-1'", Long.class);
            awaitQuietly(bothHaveRead);
            if (refunded + 2_000_00 > TOTAL) {
                return false;
            }
            jdbc.update("INSERT INTO refunds (order_ref, refund_key, amount_paise) VALUES ('O-1', ?, ?)",
                    "return-" + Thread.currentThread().threadId(), 2_000_00);
            return true;
        });

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = pool.submit(refund2000);
            Future<Boolean> second = pool.submit(refund2000);
            assertThat(first.get()).isTrue();
            assertThat(second.get()).isTrue();
        }
        // ₹4,000 refunded on a ₹3,499 order: each saw ₹0 and added its row
        assertThat(jdbc.queryForObject("SELECT sum(amount_paise) FROM refunds", Long.class))
                .isEqualTo(4_000_00);
    }
    // endregion refund-sum

    static void awaitQuietly(CyclicBarrier barrier) {
        try {
            barrier.await();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
