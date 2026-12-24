package dev.commercepath.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.cart.StockHolds;
import dev.commercepath.commerce.orders.OrderMachine.Event;
import dev.commercepath.commerce.orders.OrderMachine.Status;
import dev.commercepath.commerce.orders.OrdersDb.FakePayments;
import dev.commercepath.commerce.orders.OrdersDb.FakeStock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class EffectRunnerTest {

    static final Instant NOON = OrderBookTest.NOON;
    static final long TOTAL = OrderBookTest.TOTAL;

    OrderBook book = OrdersDb.emptyBook();
    final FakeStock stock = new FakeStock();
    final FakePayments payments = new FakePayments();
    EffectRunner runner = new EffectRunner(OrdersDb.jdbc(), OrdersDb.tx(), book, stock, payments);

    /** Runs effects until none is left that is due now. */
    static void drain(EffectRunner runner, Instant now) {
        while (runner.runDue(now, 10) > 0) {
            // keep going: each run takes one effect per order
        }
    }

    // region confirm
    @Test
    void aPaidOrderIsConfirmedWhenItsStockIs() {
        book.place("O-1", TOTAL);
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);

        drain(runner, NOON);

        assertThat(stock.calls).containsExactly("confirm O-1");
        assertThat(book.find("O-1").status()).isEqualTo(Status.CONFIRMED);
    }

    @Test
    void aCancelBeforeTheStockAnsweredStillPutsTheStockBack() {
        book.place("O-1", TOTAL);
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);
        book.handle("O-1", new Event.CancelRequested("shopper"), NOON);

        drain(runner, NOON);

        assertThat(stock.calls).containsExactly("confirm O-1", "return O-1");
        assertThat(payments.refunds).containsExactly("pay_1 349900");
    }
    // endregion confirm

    // region hold-gone
    /** The cart lesson's stock holds, seen as the order's stock. */
    record Holds(StockHolds holds) implements EffectRunner.Stock {
        public boolean confirm(String orderRef) {
            return holds.confirm(orderRef) == StockHolds.Status.SOLD;
        }

        public void release(String orderRef) {
            holds.release(orderRef);
        }

        public void returnToShelf(String orderRef) {
            throw new UnsupportedOperationException("returns are not part of this test");
        }
    }

    @Test
    void aPaymentAfterTheHoldRanOutIsRefunded() {
        StockHolds holds = new StockHolds(OrdersDb.jdbc(), OrdersDb.tx());
        OrdersDb.jdbc().update("INSERT INTO stock (sku, on_hand) VALUES ('TR2-BLK-9', 1)");
        holds.reserve("O-1", Map.of("TR2-BLK-9", 1), NOON, Duration.ofMinutes(10));
        book.place("O-1", TOTAL);

        // the payment page took too long: the sweeper releases the hold at 12:11
        holds.expire(NOON.plus(Duration.ofMinutes(11)), 100);
        // and the money is captured at 12:12
        Instant late = NOON.plus(Duration.ofMinutes(12));
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), late);
        drain(new EffectRunner(OrdersDb.jdbc(), OrdersDb.tx(), book, new Holds(holds), payments), late);

        assertThat(book.find("O-1").status()).isEqualTo(Status.CANCELLED);
        assertThat(payments.refunds).containsExactly("pay_1 349900");
        // the pair is back on sale for someone else
        assertThat(holds.available("TR2-BLK-9")).isEqualTo(1);
    }
    // endregion hold-gone

    // region failures
    @Test
    void oneOrderStuckDoesNotHoldUpAnother() {
        book.place("O-1", TOTAL);
        book.place("O-2", TOTAL);
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);
        book.handle("O-2", new Event.PaymentSucceeded("pay_2", TOTAL), NOON);
        stock.down.add("O-1");

        drain(runner, NOON);

        assertThat(book.find("O-2").status()).isEqualTo(Status.CONFIRMED);
        assertThat(book.find("O-1").status()).isEqualTo(Status.PAID);

        // O-1 waits a minute before its next try
        stock.down.clear();
        assertThat(runner.runDue(NOON.plusSeconds(30), 10)).isZero();
        drain(runner, NOON.plusSeconds(60));
        assertThat(book.find("O-1").status()).isEqualTo(Status.CONFIRMED);
    }

    @Test
    void aRefundRunAgainAfterACrashIsMadeOnce() {
        book.place("O-1", TOTAL);
        book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);
        book.handle("O-1", new Event.CancelRequested("shopper"), NOON);
        drain(runner, NOON);

        // as if the runner crashed after the call, before marking it done
        OrdersDb.jdbc().update("UPDATE order_effects SET done_at = NULL WHERE kind = 'REFUND'");
        drain(runner, NOON);

        // the same effect, so the same key: the provider refunds once
        assertThat(payments.refunds).containsExactly("pay_1 349900");
    }
    // endregion failures

    // region pay-and-cancel
    @Test
    void aPaymentAndACancelAtOnceEndInOneRefund() throws Exception {
        for (int round = 0; round < 25; round++) {
            book = OrdersDb.emptyBook();
            FakePayments roundPayments = new FakePayments();
            book.place("O-1", TOTAL);
            CountDownLatch start = new CountDownLatch(1);

            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<?> pay = pool.submit(() -> {
                    start.await();
                    return book.handle("O-1", new Event.PaymentSucceeded("pay_1", TOTAL), NOON);
                });
                Future<?> cancel = pool.submit(() -> {
                    start.await();
                    return book.handle("O-1", new Event.CancelRequested("shopper"), NOON);
                });
                start.countDown();
                pay.get();
                cancel.get();
            }
            drain(new EffectRunner(OrdersDb.jdbc(), OrdersDb.tx(), book, new FakeStock(), roundPayments), NOON);

            // whichever came first: cancelled, and the money goes back once
            assertThat(book.find("O-1").status()).isEqualTo(Status.CANCELLED);
            assertThat(roundPayments.refunds).containsExactly("pay_1 349900");
        }
    }
    // endregion pay-and-cancel
}
