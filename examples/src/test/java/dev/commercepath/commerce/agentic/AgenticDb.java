package dev.commercepath.commerce.agentic;

import dev.commercepath.commerce.orders.OrderBook;
import java.util.List;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the agent checkout tests, with the order tables. */
final class AgenticDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private AgenticDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            jdbc.execute(OrderBook.SCHEMA);
            jdbc.execute(AgentCheckout.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    static TransactionTemplate tx() {
        return new TransactionTemplate(new JdbcTransactionManager(dataSource()));
    }

    /** Empty tables, checkout numbers from C-1, and three products on sale. */
    static AgentCheckout freshShop() {
        JdbcTemplate jdbc = jdbc();
        jdbc.execute("""
                TRUNCATE shopper_approvals, checkout_lines, checkouts, mandates, shop_prices,
                         refunds, order_effects, order_history, payments, orders""");
        jdbc.execute("ALTER SEQUENCE checkout_numbers RESTART");
        jdbc.execute("""
                INSERT INTO shop_prices VALUES
                    ('TR2-BLK-9', 'running-shoes', 349900),
                    ('SOCK-3',    'socks',          49900),
                    ('GPS-W1',    'watches',       999900)""");
        return new AgentCheckout(jdbc, tx(), new OrderBook(jdbc, tx()));
    }

    /** Each order as "ref total". */
    static List<String> orders() {
        return jdbc().queryForList("SELECT ref || ' ' || total_paise FROM orders ORDER BY ref", String.class);
    }
}
