package dev.commercepath.data.sql;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.data.sql.CatalogueQueries.CategoryLeader;
import dev.commercepath.data.sql.CatalogueQueries.ProductRow;
import dev.commercepath.data.sql.CatalogueQueries.Seller;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class CatalogueQueriesTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    // region data
    /** A small shop: BAG-2 has no category, CAP-3 was never ordered, and order 3 was a guest checkout. */
    static final String DATA = """
            INSERT INTO categories VALUES (1, 'Shoes'), (2, 'Socks');
            INSERT INTO customers VALUES (1, 'asha@example.com'), (2, 'ravi@example.com'), (3, 'meera@example.com');
            INSERT INTO products VALUES
                (1, 'RUN-9', 1, 399900), (2, 'TRL-4', 1, 549900), (3, 'SOX-1', 2, 19900),
                (4, 'BAG-2', NULL, 129900), (5, 'CAP-3', 1, 49900);
            INSERT INTO orders VALUES
                (1, 1, '2026-12-01 10:00+05:30'), (2, 2, '2026-12-02 11:00+05:30'), (3, NULL, '2026-12-03 12:00+05:30');
            INSERT INTO order_lines VALUES
                (1, 1, 1), (1, 3, 3), (2, 2, 2), (2, 3, 2), (3, 4, 1), (3, 1, 1);
            """;
    // endregion data

    Connection connection;

    @BeforeAll
    static void schema() throws SQLException {
        try (Connection c = connect(); Statement statement = c.createStatement()) {
            CatalogueQueries.createSchema(c);
            statement.execute(DATA);
        }
    }

    @BeforeEach
    void open() throws SQLException {
        connection = connect();
    }

    @AfterEach
    void close() throws SQLException {
        connection.close();
    }

    static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    // region joins
    @Test
    void anInnerJoinDropsTheProductWithNoCategory() throws SQLException {
        assertThat(CatalogueQueries.categorised(connection)).extracting(ProductRow::sku)
                .containsExactly("CAP-3", "RUN-9", "SOX-1", "TRL-4");   // no BAG-2
    }

    @Test
    void aLeftJoinKeepsItWithANullCategory() throws SQLException {
        assertThat(CatalogueQueries.allWithCategory(connection)).containsExactly(
                new ProductRow("BAG-2", null),
                new ProductRow("CAP-3", "Shoes"),
                new ProductRow("RUN-9", "Shoes"),
                new ProductRow("SOX-1", "Socks"),
                new ProductRow("TRL-4", "Shoes"));
    }

    @Test
    void notExistsFindsTheProductNobodyOrdered() throws SQLException {
        assertThat(CatalogueQueries.neverOrdered(connection)).containsExactly("CAP-3");
    }
    // endregion joins

    // region aggregates
    @Test
    void bestSellersAddUpEveryLine() throws SQLException {
        assertThat(CatalogueQueries.bestSellers(connection, 3)).containsExactly(
                new Seller("SOX-1", 5), new Seller("RUN-9", 2), new Seller("TRL-4", 2));
    }

    @Test
    void aWindowFunctionPicksTheLeaderInEachCategory() throws SQLException {
        assertThat(CatalogueQueries.leaderPerCategory(connection)).containsExactly(
                new CategoryLeader("Shoes", "RUN-9", 2),    // a tie with TRL-4, settled by the SKU
                new CategoryLeader("Socks", "SOX-1", 5));
    }
    // endregion aggregates
}
