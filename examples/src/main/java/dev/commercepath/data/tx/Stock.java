package dev.commercepath.data.tx;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Four ways to take units out of stock. Each method runs in the caller's transaction on the given connection. */
public final class Stock {

    private Stock() {}

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE stock (
                sku       text   PRIMARY KEY,
                available int    NOT NULL CHECK (available >= 0),
                version   bigint NOT NULL DEFAULT 0
            );
            """;
    // endregion schema

    public static int available(Connection connection, String sku) throws SQLException {
        return read(connection, "SELECT available FROM stock WHERE sku = ?", sku);
    }

    // region read-then-write
    /** Reads the count, decides in Java, then writes the new count. Two of these at once can both win. */
    public static boolean reserveReadThenWrite(Connection connection, String sku, int quantity) throws SQLException {
        int available = available(connection, sku);
        if (available < quantity) {
            return false;
        }
        setAvailable(connection, sku, available - quantity);   // another transaction may have run in between
        return true;
    }

    public static void setAvailable(Connection connection, String sku, int available) throws SQLException {
        update(connection, "UPDATE stock SET available = ? WHERE sku = ?", available, sku);
    }
    // endregion read-then-write

    // region atomic
    /** One statement checks and changes the row. The row lock makes a second caller wait, then re-check. */
    public static boolean reserveAtomically(Connection connection, String sku, int quantity) throws SQLException {
        return update(connection,
                "UPDATE stock SET available = available - ? WHERE sku = ? AND available >= ?",
                quantity, sku, quantity) == 1;
    }
    // endregion atomic

    // region for-update
    /** Locks the row while reading it, so nobody else can change it until this transaction ends. */
    public static boolean reserveWithLock(Connection connection, String sku, int quantity) throws SQLException {
        int available = read(connection, "SELECT available FROM stock WHERE sku = ? FOR UPDATE", sku);
        if (available < quantity) {
            return false;
        }
        return update(connection, "UPDATE stock SET available = ? WHERE sku = ?", available - quantity, sku) == 1;
    }
    // endregion for-update

    // region optimistic
    public record Versioned(int available, long version) {}

    public static Versioned readVersioned(Connection connection, String sku) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT available, version FROM stock WHERE sku = ?")) {
            statement.setString(1, sku);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("no stock row for " + sku);
                }
                return new Versioned(row.getInt(1), row.getLong(2));
            }
        }
    }

    /** Writes only if nobody changed the row since it was read. False means: read again and decide again. */
    public static boolean writeIfUnchanged(Connection connection, String sku, int available, long readVersion)
            throws SQLException {
        return update(connection,
                "UPDATE stock SET available = ?, version = version + 1 WHERE sku = ? AND version = ?",
                available, sku, readVersion) == 1;
    }
    // endregion optimistic

    // region basket
    /**
     * Reserves a whole basket, or nothing. The rows are locked in SKU order, whatever order the basket lists
     * them in, so two baskets with the same items can never each hold a lock the other is waiting for.
     */
    public static boolean reserveBasket(Connection connection, Map<String, Integer> basket) throws SQLException {
        Map<String, Integer> sorted = new TreeMap<>(basket);
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, Integer> line : sorted.entrySet()) {
            int available = read(connection, "SELECT available FROM stock WHERE sku = ? FOR UPDATE", line.getKey());
            if (available < line.getValue()) {
                missing.add(line.getKey());
            }
        }
        if (!missing.isEmpty()) {
            return false;   // the caller rolls back, which releases the locks
        }
        for (Map.Entry<String, Integer> line : sorted.entrySet()) {
            update(connection, "UPDATE stock SET available = available - ? WHERE sku = ?", line.getValue(), line.getKey());
        }
        return true;
    }
    // endregion basket

    private static int read(Connection connection, String sql, String sku) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, sku);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("no stock row for " + sku);
                }
                return row.getInt(1);
            }
        }
    }

    private static int update(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            return statement.executeUpdate();
        }
    }
}
