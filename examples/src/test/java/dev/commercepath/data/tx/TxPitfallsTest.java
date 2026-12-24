package dev.commercepath.data.tx;

import static java.sql.Connection.TRANSACTION_READ_COMMITTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class TxPitfallsTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static PGSimpleDataSource dataSource;

    @BeforeAll
    static void schema() throws SQLException {
        dataSource = Db.dataSource(POSTGRES);
        Db.run(dataSource, Stock.SCHEMA + """
                CREATE TABLE subscribers (email text NOT NULL);
                CREATE TABLE members (email text NOT NULL UNIQUE);
                CREATE SEQUENCE order_numbers;
                """);
    }

    static String state(Throwable e) {
        Throwable cause = e;
        while (cause != null && !(cause instanceof SQLException)) {
            cause = cause.getCause();
        }
        return cause == null ? null : ((SQLException) cause).getSQLState();
    }

    // region deadlock
    @Test
    void lockingTheSameRowsInOppositeOrderDeadlocks() throws Exception {
        Db.run(dataSource, "TRUNCATE stock; INSERT INTO stock VALUES ('RUN-9', 100, 0), ('SOX-1', 100, 0)");
        String take = "UPDATE stock SET available = available - 1 WHERE sku = ?";
        List<String> failures = new ArrayList<>();

        try (Connection asha = Db.begin(dataSource, TRANSACTION_READ_COMMITTED);
                Connection ravi = Db.begin(dataSource, TRANSACTION_READ_COMMITTED);
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            update(asha, take, "RUN-9");                              // Asha: shoes, then socks
            update(ravi, take, "SOX-1");                              // Ravi: socks, then shoes
            Future<?> ashaWaits = pool.submit(() -> update(asha, take, "SOX-1"));
            Thread.sleep(200);                                        // let Asha start waiting for Ravi
            try {
                update(ravi, take, "RUN-9");                          // now each waits for the other
            } catch (SQLException e) {
                failures.add("ravi " + e.getSQLState());
            }
            try {
                ashaWaits.get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                failures.add("asha " + state(e));
            }
            asha.rollback();
            ravi.rollback();
        }

        assertThat(failures).hasSize(1);                              // PostgreSQL broke the cycle...
        assertThat(failures.getFirst()).endsWith("40P01");            // ...by aborting one with deadlock_detected
    }
    // endregion deadlock

    // region check-then-insert
    @Test
    void checkingBeforeInsertingDoesNotPreventDuplicates() throws SQLException {
        try (Connection asha = Db.begin(dataSource, TRANSACTION_READ_COMMITTED);
                Connection ravi = Db.begin(dataSource, TRANSACTION_READ_COMMITTED)) {
            assertThat(count(asha, "subscribers", "asha@example.com")).isZero();
            assertThat(count(ravi, "subscribers", "asha@example.com")).isZero();   // a double-click, say
            update(asha, "INSERT INTO subscribers VALUES (?)", "asha@example.com");
            update(ravi, "INSERT INTO subscribers VALUES (?)", "asha@example.com");
            asha.commit();
            ravi.commit();
        }
        try (Connection connection = dataSource.getConnection()) {
            assertThat(count(connection, "subscribers", "asha@example.com")).isEqualTo(2);
        }
    }

    @Test
    void aUniqueConstraintDoes() throws SQLException {
        try (Connection asha = Db.begin(dataSource, TRANSACTION_READ_COMMITTED);
                Connection ravi = Db.begin(dataSource, TRANSACTION_READ_COMMITTED)) {
            update(asha, "INSERT INTO members VALUES (?)", "asha@example.com");
            asha.commit();

            assertThatThrownBy(() -> update(ravi, "INSERT INTO members VALUES (?)", "asha@example.com"))
                    .extracting(TxPitfallsTest::state).isEqualTo("23505");   // unique_violation
            ravi.rollback();
        }
    }
    // endregion check-then-insert

    // region sequence
    @Test
    void aRolledBackTransactionStillUsesUpItsSequenceNumber() throws SQLException {
        try (Connection connection = Db.begin(dataSource, TRANSACTION_READ_COMMITTED)) {
            long first = next(connection);
            connection.rollback();                 // the order is abandoned
            long second = next(connection);
            connection.commit();

            assertThat(second).isEqualTo(first + 1);   // the first number is gone: order numbers have gaps
        }
    }
    // endregion sequence

    static long next(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("SELECT nextval('order_numbers')")) {
            row.next();
            return row.getLong(1);
        }
    }

    static long count(Connection connection, String table, String email) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT count(*) FROM " + table + " WHERE email = ?")) {
            statement.setString(1, email);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return row.getLong(1);
            }
        }
    }

    static Void update(Connection connection, String sql, String value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, value);
            statement.executeUpdate();
        }
        return null;
    }
}
