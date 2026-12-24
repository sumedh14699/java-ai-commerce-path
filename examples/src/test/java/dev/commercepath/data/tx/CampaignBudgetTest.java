package dev.commercepath.data.tx;

import static java.sql.Connection.TRANSACTION_REPEATABLE_READ;
import static java.sql.Connection.TRANSACTION_SERIALIZABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A ₹500 Diwali budget, and two ₹300 discounts that each fit on their own but not together. */
@Testcontainers(disabledWithoutDocker = true)
class CampaignBudgetTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static final long BUDGET = 500_00;
    static final long DISCOUNT = 300_00;

    static PGSimpleDataSource dataSource;

    @BeforeAll
    static void schema() throws SQLException {
        dataSource = Db.dataSource(POSTGRES);
        Db.run(dataSource, CampaignBudget.SCHEMA);
    }

    @BeforeEach
    void empty() throws SQLException {
        Db.run(dataSource, "TRUNCATE redemptions");
    }

    long spent() throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery("SELECT COALESCE(SUM(discount_paise), 0) FROM redemptions")) {
            row.next();
            return row.getLong(1);
        }
    }

    // region write-skew
    @Test
    void repeatableReadLetsBothThroughAndOverspends() throws SQLException {
        try (Connection asha = Db.begin(dataSource, TRANSACTION_REPEATABLE_READ);
                Connection ravi = Db.begin(dataSource, TRANSACTION_REPEATABLE_READ)) {
            assertThat(CampaignBudget.redeem(asha, "DIWALI", DISCOUNT, BUDGET)).isTrue();   // saw ₹0 spent
            assertThat(CampaignBudget.redeem(ravi, "DIWALI", DISCOUNT, BUDGET)).isTrue();   // also saw ₹0
            asha.commit();
            ravi.commit();
        }
        assertThat(spent()).isEqualTo(600_00);   // ₹600 from a ₹500 budget
    }

    @Test
    void serializableAbortsOneOfThem() throws SQLException {
        try (Connection asha = Db.begin(dataSource, TRANSACTION_SERIALIZABLE);
                Connection ravi = Db.begin(dataSource, TRANSACTION_SERIALIZABLE)) {
            assertThat(CampaignBudget.redeem(asha, "DIWALI", DISCOUNT, BUDGET)).isTrue();
            assertThat(CampaignBudget.redeem(ravi, "DIWALI", DISCOUNT, BUDGET)).isTrue();
            asha.commit();

            assertThatThrownBy(ravi::commit)
                    .isInstanceOf(SQLException.class)
                    .extracting(e -> ((SQLException) e).getSQLState()).isEqualTo("40001");   // serialization_failure
            ravi.rollback();
        }
        assertThat(spent()).isEqualTo(300_00);
    }
    // endregion write-skew

    // region retry-test
    @Test
    void withRetriesEveryRequestGetsAnHonestAnswer() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> answers = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 4; i++) {
                answers.add(pool.submit(() -> {
                    start.await();
                    return TransactionRetry.inTransaction(dataSource, TRANSACTION_SERIALIZABLE, 10,
                            connection -> CampaignBudget.redeem(connection, "DIWALI", DISCOUNT, BUDGET));
                }));
            }
            start.countDown();
            int granted = 0;
            for (Future<Boolean> answer : answers) {
                granted += answer.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }

            assertThat(granted).isEqualTo(1);    // one discount granted, three told "the budget is used up"
        }
        assertThat(spent()).isEqualTo(300_00);
    }
    // endregion retry-test
}
