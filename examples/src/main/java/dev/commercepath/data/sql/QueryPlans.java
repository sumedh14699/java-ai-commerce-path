package dev.commercepath.data.sql;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Asks PostgreSQL how it will run a query. A tool for tests and investigations, not for user input. */
public final class QueryPlans {

    private static final Pattern ACTUAL_ROWS = Pattern.compile("actual rows=(\\d+)");

    private QueryPlans() {}

    // region explain
    /** The plan PostgreSQL would use, without the cost estimates. The plan can change as the data grows. */
    public static String explain(Connection connection, String sql) throws SQLException {
        return lines(connection, "EXPLAIN (COSTS OFF) " + sql);
    }

    /** Runs the query and reports how many rows each step really produced. */
    public static String explainAnalyze(Connection connection, String sql) throws SQLException {
        return lines(connection, "EXPLAIN (ANALYZE, COSTS OFF, TIMING OFF, SUMMARY OFF) " + sql);
    }
    // endregion explain

    /** The largest "actual rows" figure in an EXPLAIN ANALYZE plan: the most rows any step handled. */
    public static long mostRowsHandled(String plan) {
        Matcher matcher = ACTUAL_ROWS.matcher(plan);
        long most = 0;
        while (matcher.find()) {
            most = Math.max(most, Long.parseLong(matcher.group(1)));
        }
        return most;
    }

    private static String lines(Connection connection, String sql) throws SQLException {
        StringBuilder plan = new StringBuilder();
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                plan.append(rows.getString(1)).append('\n');
            }
        }
        return plan.toString();
    }
}
