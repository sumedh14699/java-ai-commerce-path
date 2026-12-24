package dev.commercepath.commerce.orders;

import dev.commercepath.commerce.cart.StockHolds;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the order tests, with the cart's stock tables, plus fakes. */
final class OrdersDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private OrdersDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            jdbc.execute(StockHolds.SCHEMA);
            jdbc.execute(OrderBook.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    static TransactionTemplate tx() {
        return new TransactionTemplate(new JdbcTransactionManager(dataSource()));
    }

    /** Empty tables and a fresh order book. */
    static OrderBook emptyBook() {
        jdbc().execute("""
                TRUNCATE refunds, order_effects, order_history, payments, orders,
                         stock_hold_lines, stock_holds, stock""");
        return new OrderBook(jdbc(), tx());
    }

    static List<String> effects(String orderRef) {
        return jdbc().queryForList("""
                SELECT kind || coalesce(' ' || payment_ref || ' ' || amount_paise, '')
                FROM order_effects WHERE order_ref = ? ORDER BY id""", String.class, orderRef);
    }

    /** Stock that answers as the test says, remembers each call, and can be down for one order. */
    static final class FakeStock implements EffectRunner.Stock {
        final List<String> calls = new ArrayList<>();
        final Set<String> down = new HashSet<>();
        boolean holdStillThere = true;

        @Override
        public synchronized boolean confirm(String orderRef) {
            if (down.contains(orderRef)) {
                throw new UncheckedIOException(new IOException("stock service timed out"));
            }
            calls.add("confirm " + orderRef);
            return holdStillThere;
        }

        @Override
        public synchronized void release(String orderRef) {
            calls.add("release " + orderRef);
        }

        @Override
        public synchronized void returnToShelf(String orderRef) {
            calls.add("return " + orderRef);
        }
    }

    /** A payment provider that keeps idempotency keys, as real ones do, and can be down. */
    static final class FakePayments implements EffectRunner.Payments {
        final List<String> refunds = new ArrayList<>();
        final Set<String> keys = new HashSet<>();
        int failuresLeft;

        @Override
        public synchronized void refund(String paymentRef, long amountPaise, String idempotencyKey) {
            if (failuresLeft > 0) {
                failuresLeft--;
                throw new UncheckedIOException(new IOException("provider unavailable"));
            }
            if (keys.add(idempotencyKey)) {
                refunds.add(paymentRef + " " + amountPaise);
            }
        }
    }
}
