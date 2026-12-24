package dev.commercepath.interview.design;

import java.util.List;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the back-in-stock tests. */
final class AlertsDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private AlertsDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            new JdbcTemplate(dataSource).execute(RestockAlerts.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    /** Empty tables, and the rules from the lesson: 3 per unit, at most 500. */
    static RestockAlerts freshAlerts() {
        jdbc().execute("TRUNCATE waiting, handled_events, outbox");
        return new RestockAlerts(jdbc(),
                new TransactionTemplate(new JdbcTransactionManager(dataSource())),
                new RestockAlerts.Rules(3, 500));
    }

    /** The customers with an outbox row, in the order the rows were written. */
    static List<String> outbox() {
        return jdbc().queryForList("SELECT customer_id FROM outbox ORDER BY id", String.class);
    }
}
