package dev.commercepath.kafka.patterns;

import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL for the pattern tests, started on first use, emptied before each test. */
final class ShopDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private ShopDb() {}

    static synchronized DataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            new JdbcTemplate(dataSource).execute(OrderPlacement.SCHEMA + IdempotentPointsLedger.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    static TransactionTemplate tx() {
        return new TransactionTemplate(new JdbcTransactionManager(dataSource()));
    }

    static void reset() {
        jdbc().execute("TRUNCATE orders, outbox, processed_events, loyalty_points RESTART IDENTITY");
    }

    static int unpublished() {
        Integer count = jdbc().queryForObject("SELECT count(*) FROM outbox WHERE published_at IS NULL", Integer.class);
        return count == null ? 0 : count;
    }
}
