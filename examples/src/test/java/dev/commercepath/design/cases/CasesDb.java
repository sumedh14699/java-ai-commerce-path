package dev.commercepath.design.cases;

import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the design case tests, started on first use. */
final class CasesDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private CasesDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            new JdbcTemplate(dataSource).execute(ProductSearch.SCHEMA + FlashSale.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    static TransactionTemplate tx() {
        return new TransactionTemplate(new JdbcTransactionManager(dataSource()));
    }
}
