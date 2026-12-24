package dev.commercepath.data.sql;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.data.sql.CatalogueQueries.OrderRef;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class SqlPitfallsTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    Connection connection;

    @BeforeEach
    void freshShop() throws SQLException {
        connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
            CatalogueQueries.createSchema(connection);
            statement.execute(CatalogueQueriesTest.DATA);
        }
    }

    @AfterEach
    void close() throws SQLException {
        connection.close();
    }

    List<String> strings(String sql) throws SQLException {
        return CatalogueQueries.strings(connection, sql);
    }

    // region not-in
    @Test
    void notInWithANullInTheListMatchesNothing() throws SQLException {
        // Order 3 was a guest checkout, so the subquery returns 1, 2 and NULL.
        assertThat(strings("""
                SELECT email FROM customers
                WHERE id NOT IN (SELECT customer_id FROM orders)
                """)).isEmpty();                                   // Meera has no orders, yet she is not found

        assertThat(strings("""
                SELECT email FROM customers c
                WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id)
                """)).containsExactly("meera@example.com");
    }
    // endregion not-in

    // region count
    @Test
    void countStarCountsTheEmptyRowThatALeftJoinAdds() throws SQLException {
        String sql = """
                SELECT c.email || ' ' || COUNT(*) || ' ' || COUNT(o.id)
                FROM customers c
                LEFT JOIN orders o ON o.customer_id = c.id
                GROUP BY c.email
                ORDER BY c.email
                """;

        assertThat(strings(sql)).containsExactly(
                "asha@example.com 1 1",
                "meera@example.com 1 0",    // COUNT(*) says one order; COUNT(o.id) correctly says none
                "ravi@example.com 1 1");
    }
    // endregion count

    // region where-on-left-join
    @Test
    void aWhereOnTheRightHandTableTurnsALeftJoinIntoAnInnerJoin() throws SQLException {
        assertThat(strings("""
                SELECT c.email
                FROM customers c
                LEFT JOIN orders o ON o.customer_id = c.id
                WHERE o.placed_at >= '2026-12-02'
                ORDER BY c.email
                """)).containsExactly("ravi@example.com");          // Asha and Meera are gone

        assertThat(strings("""
                SELECT c.email
                FROM customers c
                LEFT JOIN orders o ON o.customer_id = c.id AND o.placed_at >= '2026-12-02'
                ORDER BY c.email
                """)).containsExactly("asha@example.com", "meera@example.com", "ravi@example.com");
    }
    // endregion where-on-left-join

    // region offset-shift
    @Test
    void aNewOrderShiftsOffsetPagesSoARowAppearsTwice() throws SQLException {
        insertOrders(4, 100);   // 100 more orders, newest last
        List<OrderRef> firstPage = CatalogueQueries.newestOrdersByOffset(connection, 0, 10);

        insertOrders(200, 1);   // someone places an order while the customer reads page one

        List<OrderRef> secondByOffset = CatalogueQueries.newestOrdersByOffset(connection, 10, 10);
        List<OrderRef> secondByKeyset = CatalogueQueries.newestOrders(connection, firstPage.getLast(), 10);

        assertThat(secondByOffset.getFirst()).isEqualTo(firstPage.getLast());            // shown twice
        assertThat(secondByKeyset).doesNotContainAnyElementsOf(firstPage);
        assertThat(secondByKeyset.getFirst().id()).isEqualTo(firstPage.getLast().id() - 1);
    }
    // endregion offset-shift

    @Test
    void keysetPagesWalkEveryOrderOnce() throws SQLException {
        insertOrders(4, 100);
        List<Long> seen = new ArrayList<>();
        OrderRef after = null;
        List<OrderRef> page;
        do {
            page = CatalogueQueries.newestOrders(connection, after, 7);
            page.forEach(order -> seen.add(order.id()));
            after = page.isEmpty() ? after : page.getLast();
        } while (!page.isEmpty());

        assertThat(seen).hasSize(103).doesNotHaveDuplicates();
        assertThat(seen.getFirst()).isEqualTo(103L);
    }

    /** Orders from {@code firstId} on, one minute apart, after the sample orders from December 2026. */
    void insertOrders(long firstId, int count) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO orders
                SELECT g, 1, timestamptz '2026-12-10 00:00+05:30' + g * interval '1 minute'
                FROM generate_series(?::bigint, ?::bigint) g
                """)) {
            statement.setLong(1, firstId);
            statement.setLong(2, firstId + count - 1);
            statement.executeUpdate();
        }
    }
}
