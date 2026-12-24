package dev.commercepath.commerce.cart;

import java.util.Map;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the cart tests, started on first use. */
final class CartDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private CartDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            new JdbcTemplate(dataSource).execute(StockHolds.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    static TransactionTemplate tx() {
        return new TransactionTemplate(new JdbcTransactionManager(dataSource()));
    }

    /** Empty tables, then this much on the shelf for each SKU and nothing held. */
    static StockHolds shelf(Map<String, Integer> onHand) {
        JdbcTemplate jdbc = jdbc();
        jdbc.execute("TRUNCATE stock_hold_lines, stock_holds, stock");
        onHand.forEach((sku, count) -> jdbc.update("INSERT INTO stock (sku, on_hand) VALUES (?, ?)", sku, count));
        return new StockHolds(jdbc, tx());
    }

    static int onHand(String sku) {
        return jdbc().queryForObject("SELECT on_hand FROM stock WHERE sku = ?", Integer.class, sku);
    }

    static int reserved(String sku) {
        return jdbc().queryForObject("SELECT reserved FROM stock WHERE sku = ?", Integer.class, sku);
    }
}
