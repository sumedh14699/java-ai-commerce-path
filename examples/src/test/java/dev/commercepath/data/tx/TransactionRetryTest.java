package dev.commercepath.data.tx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The retry rules, with a mocked connection: no database needed. */
class TransactionRetryTest {

    DataSource dataSource;
    Connection connection;

    @BeforeEach
    void mocks() throws SQLException {
        dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
    }

    static SQLException failure(String sqlState) {
        return new SQLException("simulated", sqlState);
    }

    @Test
    void aSerializationFailureIsRetriedAndTheSecondAttemptCommits() throws SQLException {
        AtomicInteger attempts = new AtomicInteger();

        String result = TransactionRetry.inTransaction(dataSource, Connection.TRANSACTION_SERIALIZABLE, 3, c -> {
            if (attempts.incrementAndGet() == 1) {
                throw failure("40001");
            }
            return "done";
        });

        assertThat(result).isEqualTo("done");
        assertThat(attempts).hasValue(2);
        verify(connection, times(1)).rollback();
        verify(connection, times(1)).commit();
    }

    @Test
    void aDeadlockIsRetriedToo() throws SQLException {
        AtomicInteger attempts = new AtomicInteger();

        TransactionRetry.inTransaction(dataSource, Connection.TRANSACTION_READ_COMMITTED, 3, c -> {
            if (attempts.incrementAndGet() == 1) {
                throw failure("40P01");
            }
            return null;
        });

        assertThat(attempts).hasValue(2);
    }

    @Test
    void otherErrorsAreNotRetried() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> TransactionRetry.inTransaction(dataSource, Connection.TRANSACTION_SERIALIZABLE, 3, c -> {
            attempts.incrementAndGet();
            throw failure("23505");   // unique_violation: running it again would fail again
        })).isInstanceOf(SQLException.class);

        assertThat(attempts).hasValue(1);
    }

    @Test
    void itGivesUpAfterTheLastAttempt() {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> TransactionRetry.inTransaction(dataSource, Connection.TRANSACTION_SERIALIZABLE, 3, c -> {
            attempts.incrementAndGet();
            throw failure("40001");
        })).extracting(e -> ((SQLException) e).getSQLState()).isEqualTo("40001");

        assertThat(attempts).hasValue(3);
    }

    @Test
    void aBugInTheWorkRollsBackAndIsNotRetried() throws SQLException {
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> TransactionRetry.inTransaction(dataSource, Connection.TRANSACTION_SERIALIZABLE, 3, c -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("bug");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(attempts).hasValue(1);
        verify(connection).rollback();
        verify(connection, never()).commit();
    }
}
