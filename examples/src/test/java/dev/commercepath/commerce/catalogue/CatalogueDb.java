package dev.commercepath.commerce.catalogue;

import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the catalogue tests, started on first use. */
final class CatalogueDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private CatalogueDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            new JdbcTemplate(dataSource).execute(CatalogueStore.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    static TransactionTemplate tx() {
        return new TransactionTemplate(new JdbcTransactionManager(dataSource()));
    }

    static CatalogueStore emptyStore() {
        jdbc().execute("TRUNCATE variant_offers, catalogue_variants, catalogue_products");
        return new CatalogueStore(jdbc(), tx());
    }
}
