package dev.commercepath.data.tx;

import static java.sql.Connection.TRANSACTION_READ_COMMITTED;
import static java.sql.Connection.TRANSACTION_REPEATABLE_READ;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class StockTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static PGSimpleDataSource dataSource;

    @BeforeAll
    static void schema() throws SQLException {
        dataSource = Db.dataSource(POSTGRES);
        Db.run(dataSource, Stock.SCHEMA);
    }

    @BeforeEach
    void stock() throws SQLException {
        Db.run(dataSource, "TRUNCATE stock; INSERT INTO stock VALUES ('RUN-9', 1, 0), ('SOX-1', 10, 0)");
    }

    Connection begin() throws SQLException {
        return Db.begin(dataSource, TRANSACTION_READ_COMMITTED);   // PostgreSQL's default
    }

    // region lost-update
    @Test
    void readThenWriteIsCorrectWhenItRunsAlone() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(Stock.reserveReadThenWrite(connection, "RUN-9", 1)).isTrue();
            assertThat(Stock.reserveReadThenWrite(connection, "RUN-9", 1)).isFalse();   // none left
        }
    }

    @Test
    void readThenWriteSellsTheLastPairTwice() throws SQLException {
        try (Connection asha = begin(); Connection ravi = begin()) {
            int ashaSaw = Stock.available(asha, "RUN-9");
            int raviSaw = Stock.available(ravi, "RUN-9");   // Asha has not written yet: both see 1

            Stock.setAvailable(asha, "RUN-9", ashaSaw - 1);
            asha.commit();
            Stock.setAvailable(ravi, "RUN-9", raviSaw - 1); // overwrites Asha's 0 with another 0
            ravi.commit();

            assertThat(ashaSaw).isEqualTo(1);
            assertThat(raviSaw).isEqualTo(1);               // two customers were each sold the one pair
        }
    }
    // endregion lost-update

    // region atomic-test
    @Test
    void anAtomicUpdateNeverOversells() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    try (Connection connection = dataSource.getConnection()) {   // autocommit: one statement
                        return Stock.reserveAtomically(connection, "SOX-1", 1);
                    }
                }));
            }
            start.countDown();
            int reserved = 0;
            for (Future<Boolean> result : results) {
                reserved += result.get(10, TimeUnit.SECONDS) ? 1 : 0;
            }

            assertThat(reserved).isEqualTo(10);   // 20 tries for 10 pairs of socks
        }
        try (Connection connection = dataSource.getConnection()) {
            assertThat(Stock.available(connection, "SOX-1")).isZero();
        }
    }
    // endregion atomic-test

    // region for-update-test
    @Test
    void aLockedRowMakesTheSecondBuyerWaitThenSeeTheNewCount() throws Exception {
        try (Connection asha = begin(); Connection ravi = begin();
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            assertThat(Stock.reserveWithLock(asha, "RUN-9", 1)).isTrue();   // Asha holds the row lock

            Future<Boolean> raviTries = pool.submit(() -> Stock.reserveWithLock(ravi, "RUN-9", 1));
            assertThatThrownBy(() -> raviTries.get(300, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);                    // still waiting for the lock

            asha.commit();
            assertThat(raviTries.get(5, TimeUnit.SECONDS)).isFalse();         // then reads 0, and declines
            ravi.commit();
        }
    }

    @Test
    void noWaitFailsAtOnceInsteadOfWaiting() throws SQLException {
        try (Connection asha = begin(); Connection ravi = begin()) {
            Stock.reserveWithLock(asha, "RUN-9", 1);

            assertThatThrownBy(() -> ravi.createStatement()
                    .executeQuery("SELECT available FROM stock WHERE sku = 'RUN-9' FOR UPDATE NOWAIT"))
                    .isInstanceOf(SQLException.class)
                    .extracting(e -> ((SQLException) e).getSQLState()).isEqualTo("55P03");   // lock_not_available
            ravi.rollback();
            asha.commit();
        }
    }
    // endregion for-update-test

    // region optimistic-test
    @Test
    void aVersionCheckRefusesTheWriteBasedOnAStaleRead() throws SQLException {
        try (Connection asha = dataSource.getConnection(); Connection ravi = dataSource.getConnection()) {
            Stock.Versioned ashaSaw = Stock.readVersioned(asha, "RUN-9");
            Stock.Versioned raviSaw = Stock.readVersioned(ravi, "RUN-9");   // both: 1 available, version 0

            assertThat(Stock.writeIfUnchanged(asha, "RUN-9", ashaSaw.available() - 1, ashaSaw.version())).isTrue();
            assertThat(Stock.writeIfUnchanged(ravi, "RUN-9", raviSaw.available() - 1, raviSaw.version())).isFalse();

            assertThat(Stock.readVersioned(ravi, "RUN-9")).isEqualTo(new Stock.Versioned(0, 1));   // read again
        }
    }
    // endregion optimistic-test

    // region isolation
    @Test
    void readCommittedSeesOtherCommitsBetweenItsStatements() throws SQLException {
        try (Connection report = begin(); Connection buyer = dataSource.getConnection()) {
            assertThat(Stock.available(report, "SOX-1")).isEqualTo(10);
            Stock.reserveAtomically(buyer, "SOX-1", 4);                // commits at once
            assertThat(Stock.available(report, "SOX-1")).isEqualTo(6);  // same transaction, new answer
            report.commit();
        }
    }

    @Test
    void repeatableReadKeepsOneSnapshotAndRefusesTheLostUpdate() throws SQLException {
        try (Connection asha = Db.begin(dataSource, TRANSACTION_REPEATABLE_READ);
                Connection ravi = dataSource.getConnection()) {
            int ashaSaw = Stock.available(asha, "RUN-9");
            Stock.reserveAtomically(ravi, "RUN-9", 1);                  // Ravi takes the pair and commits

            assertThat(Stock.available(asha, "RUN-9")).isEqualTo(ashaSaw);   // Asha still sees 1
            assertThatThrownBy(() -> Stock.setAvailable(asha, "RUN-9", ashaSaw - 1))
                    .isInstanceOf(SQLException.class)
                    .extracting(e -> ((SQLException) e).getSQLState()).isEqualTo("40001");
            asha.rollback();
        }
    }
    // endregion isolation

    // region basket-test
    @Test
    void basketsLockedInSkuOrderNeverDeadlock() throws Exception {
        Db.run(dataSource, "UPDATE stock SET available = 1000");
        Map<String, Integer> socksFirst = new LinkedHashMap<>(Map.of("SOX-1", 1));
        socksFirst.put("RUN-9", 1);
        Map<String, Integer> shoesFirst = new LinkedHashMap<>(Map.of("RUN-9", 1));
        shoesFirst.put("SOX-1", 1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> one = pool.submit(() -> reserveRepeatedly(socksFirst));
            Future<?> two = pool.submit(() -> reserveRepeatedly(shoesFirst));
            one.get(60, TimeUnit.SECONDS);   // any deadlock would surface here as an exception
            two.get(60, TimeUnit.SECONDS);
        }
        try (Connection connection = dataSource.getConnection()) {
            assertThat(Stock.available(connection, "RUN-9")).isEqualTo(800);
            assertThat(Stock.available(connection, "SOX-1")).isEqualTo(800);
        }
    }
    // endregion basket-test

    Void reserveRepeatedly(Map<String, Integer> basket) throws SQLException {
        for (int i = 0; i < 100; i++) {
            try (Connection connection = begin()) {
                assertThat(Stock.reserveBasket(connection, basket)).isTrue();
                connection.commit();
            }
        }
        return null;
    }
}
