package dev.commercepath.commerce.hybris;

import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 17 for the catalogue sync tests. */
final class HybrisDb {

    private static PostgreSQLContainer postgres;
    private static PGSimpleDataSource dataSource;

    private HybrisDb() {}

    static synchronized PGSimpleDataSource dataSource() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            dataSource = new PGSimpleDataSource();
            dataSource.setUrl(postgres.getJdbcUrl());
            dataSource.setUser(postgres.getUsername());
            dataSource.setPassword(postgres.getPassword());
            new JdbcTemplate(dataSource).execute(CatalogSync.SCHEMA);
        }
        return dataSource;
    }

    static JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource());
    }

    /** Empty tables and a fresh sync. */
    static CatalogSync emptyCatalogue() {
        jdbc().execute("TRUNCATE catalog_products, sync_stamps");
        return new CatalogSync(jdbc());
    }

    /** The online price, approved or not: what the sync wrote. */
    static Long onlinePrice(String code) {
        return jdbc().query("SELECT price_paise FROM catalog_products WHERE version = 'online' AND code = ?",
                (row, n) -> row.getLong(1), code).stream().findFirst().orElse(null);
    }
}
