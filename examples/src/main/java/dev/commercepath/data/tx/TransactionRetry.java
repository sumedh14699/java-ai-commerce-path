package dev.commercepath.data.tx;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import javax.sql.DataSource;

// region retry
/**
 * Runs work in a transaction, and runs it again when PostgreSQL aborts it with a serialization failure
 * (SQLSTATE 40001) or a deadlock (40P01). Both mean "nothing was saved: try the whole transaction again".
 */
public final class TransactionRetry {

    /** The work to run. It must be safe to run more than once: no emails or payment calls inside. */
    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private static final Set<String> RETRYABLE = Set.of("40001", "40P01");

    private TransactionRetry() {}

    public static <T> T inTransaction(DataSource dataSource, int isolation, int maxAttempts, Work<T> work)
            throws SQLException {
        for (int attempt = 1; ; attempt++) {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                connection.setTransactionIsolation(isolation);
                try {
                    T result = work.run(connection);
                    connection.commit();
                    return result;
                } catch (SQLException e) {
                    connection.rollback();
                    if (!RETRYABLE.contains(e.getSQLState()) || attempt >= maxAttempts) {
                        throw e;
                    }
                } catch (RuntimeException e) {
                    connection.rollback();   // a bug in the work: end the transaction, and do not retry
                    throw e;
                }
            }
        }
    }
}
// endregion retry
