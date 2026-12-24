package dev.commercepath.data.sql;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Query plans on enough data for the planner's choices to matter: 50,000 customers and 200,000 orders. */
@Testcontainers(disabledWithoutDocker = true)
class QueryPlansTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    // region seed
    static final String SEED = """
            INSERT INTO customers
                SELECT g, 'Customer' || g || '@Example.com' FROM generate_series(1, 50000) g;
            INSERT INTO orders
                SELECT g,
                       CASE WHEN g % 10 = 0 THEN NULL ELSE 1 + g % 50000 END,
                       timestamptz '2026-01-01 00:00+00' + g * interval '1 minute'
                FROM generate_series(1, 200000) g;
            INSERT INTO orders   -- one business account with a long order history
                SELECT 200000 + g, 7, timestamptz '2025-06-01 00:00+00' + g * interval '1 minute'
                FROM generate_series(1, 20000) g;
            """;
    // endregion seed

    Connection connection;
    String test;

    @BeforeAll
    static void load() throws SQLException {
        try (Connection c = connect(); Statement statement = c.createStatement()) {
            CatalogueQueries.createSchema(c);
            statement.execute(SEED);
            statement.execute("VACUUM ANALYZE");   // fresh statistics, and a visibility map for index-only scans
        }
    }

    @BeforeEach
    void open(TestInfo info) throws SQLException {
        connection = connect();
        test = info.getDisplayName();
    }

    @AfterEach
    void dropTheTestsIndexes() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    DROP INDEX IF EXISTS orders_customer_idx, orders_customer_placed_idx, orders_customer_covering_idx,
                        orders_placed_id_idx, customers_email_idx, customers_lower_email_idx
                    """);
        }
        connection.close();
    }

    static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    void run(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    String explain(String sql) throws SQLException {
        String plan = QueryPlans.explain(connection, sql);
        System.out.println("PLAN " + test + "\n" + plan);   // the lesson quotes these from the CI log
        return plan;
    }

    String explainAnalyze(String sql) throws SQLException {
        String plan = QueryPlans.explainAnalyze(connection, sql);
        System.out.println("PLAN " + test + "\n" + plan);
        return plan;
    }

    // region seq-scan
    @Test
    void withNoIndexPostgresReadsTheWholeTable() throws SQLException {
        String plan = explain("SELECT id FROM orders WHERE customer_id = 4242");

        assertThat(plan).contains("Seq Scan on orders");
    }
    // endregion seq-scan

    // region index
    @Test
    void anIndexOnTheFilteredColumnIsUsed() throws SQLException {
        run("CREATE INDEX orders_customer_idx ON orders (customer_id)");

        String plan = explain("SELECT id FROM orders WHERE customer_id = 4242");

        assertThat(plan).contains("orders_customer_idx").doesNotContain("Seq Scan");
    }
    // endregion index

    // region composite
    @Test
    void aTwoColumnIndexAlsoGivesTheOrderSoThereIsNoSortStep() throws SQLException {
        String newestFive = """
                SELECT id, placed_at FROM orders
                WHERE customer_id = 7
                ORDER BY placed_at DESC
                LIMIT 5
                """;
        run("CREATE INDEX orders_customer_idx ON orders (customer_id)");
        String oneColumn = explain(newestFive);                  // finds the rows, then has to sort them
        run("DROP INDEX orders_customer_idx");
        run("CREATE INDEX orders_customer_placed_idx ON orders (customer_id, placed_at)");
        String twoColumns = explain(newestFive);                 // reads the newest five, already in order

        assertThat(oneColumn).contains("Sort");
        assertThat(twoColumns).contains("Index Scan Backward using orders_customer_placed_idx").doesNotContain("Sort");
    }
    // endregion composite

    // region covering
    @Test
    void aCoveringIndexAnswersWithoutReadingTheTable() throws SQLException {
        run("CREATE INDEX orders_customer_covering_idx ON orders (customer_id) INCLUDE (placed_at)");

        String plan = explain("SELECT placed_at FROM orders WHERE customer_id = 4242");

        assertThat(plan).contains("Index Only Scan using orders_customer_covering_idx");
    }
    // endregion covering

    // region function
    @Test
    void aFunctionOnTheColumnHidesItsIndex() throws SQLException {
        run("CREATE INDEX customers_email_idx ON customers (email)");
        String query = "SELECT id FROM customers WHERE lower(email) = 'customer42@example.com'";

        assertThat(explain(query)).contains("Seq Scan on customers");

        run("CREATE INDEX customers_lower_email_idx ON customers (lower(email))");
        run("ANALYZE customers");   // statistics for the new expression

        assertThat(explain(query)).contains("customers_lower_email_idx");
    }
    // endregion function

    // region offset
    @Test
    void offsetReadsEveryRowItSkipsButAKeysetPageReadsOnlyItsOwn() throws SQLException {
        run("CREATE INDEX orders_placed_id_idx ON orders (placed_at, id)");

        String byOffset = explainAnalyze("""
                SELECT id FROM orders ORDER BY placed_at DESC, id DESC OFFSET 100000 LIMIT 20
                """);
        String byKeyset = explainAnalyze("""
                SELECT id FROM orders
                WHERE (placed_at, id) < (timestamptz '2026-01-01 00:00+00' + 100000 * interval '1 minute', 100000)
                ORDER BY placed_at DESC, id DESC
                LIMIT 20
                """);

        assertThat(QueryPlans.mostRowsHandled(byOffset)).isGreaterThanOrEqualTo(100_020);
        assertThat(QueryPlans.mostRowsHandled(byKeyset)).isEqualTo(20);
    }
    // endregion offset

    @Test
    void mostRowsHandledReadsTheLargestActualRowCount() {
        String plan = """
                Limit (actual rows=20 loops=1)
                  ->  Index Scan Backward using orders_placed_id_idx on orders (actual rows=100020 loops=1)
                """;
        assertThat(QueryPlans.mostRowsHandled(plan)).isEqualTo(100_020);
    }
}
