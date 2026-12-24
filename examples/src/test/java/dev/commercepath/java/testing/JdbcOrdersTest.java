package dev.commercepath.java.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.java.testing.Checkout.Line;
import dev.commercepath.java.testing.Checkout.Order;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

// region container
/**
 * Runs against a real PostgreSQL in a Docker container. Without Docker, JUnit reports these tests as skipped
 * instead of failing them; CI has Docker, so they run there.
 */
@Testcontainers(disabledWithoutDocker = true)
class JdbcOrdersTest {

    @Container   // static: one container for the whole class, started before the first test
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    private PGSimpleDataSource dataSource;
    private JdbcOrders orders;

    @BeforeEach
    void freshTables() throws SQLException {
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(JdbcOrders.SCHEMA);
            statement.execute("TRUNCATE order_lines, orders");   // each test starts empty
        }
        orders = new JdbcOrders(dataSource);
    }
    // endregion container

    private static final List<Line> CART = List.of(new Line("RUN-9", 1), new Line("SOX-1", 3));

    @Test
    void savesAnOrderAndReadsItBack() {
        String id = orders.save(new Order("key-1", "c-7", CART, 4_596_00L));

        assertThat(orders.find(id)).contains(new Order("key-1", "c-7", CART, 4_596_00L));
        assertThat(orders.find("999999")).isEmpty();
    }

    // region idempotent
    @Test
    void savingTheSameKeyTwiceKeepsOneOrder() throws SQLException {
        String first = orders.save(new Order("key-1", "c-7", CART, 4_596_00L));
        String second = orders.save(new Order("key-1", "c-7", CART, 4_596_00L));

        assertThat(second).isEqualTo(first);
        assertThat(count("orders")).isEqualTo(1);
        assertThat(count("order_lines")).isEqualTo(2);
    }

    @Test
    void eightRequestsWithTheSameKeyAtOnceStillKeepOneOrder() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> ids = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                ids.add(pool.submit(() -> {
                    start.await();
                    return orders.save(new Order("key-1", "c-7", CART, 4_596_00L));
                }));
            }
            start.countDown();
            for (Future<String> id : ids) {
                assertThat(id.get(30, TimeUnit.SECONDS)).isEqualTo(ids.get(0).get());
            }
        }

        assertThat(count("orders")).isEqualTo(1);   // the unique constraint decides, not the Java code
    }
    // endregion idempotent

    // region constraint
    @Test
    void theDatabaseRejectsANegativeTotal() {
        assertThatThrownBy(() -> orders.save(new Order("key-2", "c-7", CART, -1)))
                .isInstanceOf(IllegalStateException.class)
                .cause()
                .isInstanceOfSatisfying(SQLException.class,
                        e -> assertThat(e.getSQLState()).isEqualTo("23514"));   // PostgreSQL: check_violation
    }
    // endregion constraint

    private long count(String table) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT count(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
