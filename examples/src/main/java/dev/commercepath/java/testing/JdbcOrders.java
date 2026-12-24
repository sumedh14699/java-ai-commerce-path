package dev.commercepath.java.testing;

import dev.commercepath.java.testing.Checkout.Line;
import dev.commercepath.java.testing.Checkout.Order;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/** Orders in PostgreSQL, with plain JDBC. The SQL uses PostgreSQL features, so its tests need PostgreSQL. */
public final class JdbcOrders implements Checkout.Orders {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS orders (
                id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                idempotency_key TEXT   NOT NULL UNIQUE,
                customer_id     TEXT   NOT NULL,
                total_paise     BIGINT NOT NULL CHECK (total_paise >= 0)
            );
            CREATE TABLE IF NOT EXISTS order_lines (
                order_id BIGINT NOT NULL REFERENCES orders (id),
                line_no  INT    NOT NULL,
                sku      TEXT   NOT NULL,
                quantity INT    NOT NULL CHECK (quantity > 0),
                PRIMARY KEY (order_id, line_no)
            );
            """;
    // endregion schema

    private final DataSource dataSource;

    public JdbcOrders(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // region save
    @Override
    public String save(Order order) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Optional<Long> inserted = insertOrder(connection, order);
                if (inserted.isEmpty()) {   // this key was saved before: return that order, change nothing
                    long existing = idForKey(connection, order.idempotencyKey());
                    connection.rollback();
                    return String.valueOf(existing);
                }
                insertLines(connection, inserted.get(), order.lines());
                connection.commit();
                return String.valueOf(inserted.get());
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("could not save order " + order.idempotencyKey(), e);
        }
    }

    private static Optional<Long> insertOrder(Connection connection, Order order) throws SQLException {
        String sql = """
                INSERT INTO orders (idempotency_key, customer_id, total_paise) VALUES (?, ?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING
                RETURNING id
                """;
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            insert.setString(1, order.idempotencyKey());
            insert.setString(2, order.customerId());
            insert.setLong(3, order.totalPaise());
            try (ResultSet rows = insert.executeQuery()) {
                return rows.next() ? Optional.of(rows.getLong(1)) : Optional.empty();
            }
        }
    }
    // endregion save

    private static void insertLines(Connection connection, long orderId, List<Line> lines) throws SQLException {
        String sql = "INSERT INTO order_lines (order_id, line_no, sku, quantity) VALUES (?, ?, ?, ?)";
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            for (int i = 0; i < lines.size(); i++) {
                insert.setLong(1, orderId);
                insert.setInt(2, i + 1);
                insert.setString(3, lines.get(i).sku());
                insert.setInt(4, lines.get(i).quantity());
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static long idForKey(Connection connection, String idempotencyKey) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id FROM orders WHERE idempotency_key = ?")) {
            select.setString(1, idempotencyKey);
            try (ResultSet rows = select.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("no order for key " + idempotencyKey);
                }
                return rows.getLong(1);
            }
        }
    }

    /** Reads an order back, with its lines in the order they were placed. */
    public Optional<Order> find(String orderId) {
        String orderSql = "SELECT idempotency_key, customer_id, total_paise FROM orders WHERE id = ?";
        String linesSql = "SELECT sku, quantity FROM order_lines WHERE order_id = ? ORDER BY line_no";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement selectOrder = connection.prepareStatement(orderSql);
                PreparedStatement selectLines = connection.prepareStatement(linesSql)) {
            long id = Long.parseLong(orderId);
            selectOrder.setLong(1, id);
            try (ResultSet order = selectOrder.executeQuery()) {
                if (!order.next()) {
                    return Optional.empty();
                }
                selectLines.setLong(1, id);
                List<Line> lines = new ArrayList<>();
                try (ResultSet rows = selectLines.executeQuery()) {
                    while (rows.next()) {
                        lines.add(new Line(rows.getString(1), rows.getInt(2)));
                    }
                }
                return Optional.of(new Order(order.getString(1), order.getString(2), lines, order.getLong(3)));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("could not read order " + orderId, e);
        }
    }
}
