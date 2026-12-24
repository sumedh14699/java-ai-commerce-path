package dev.commercepath.data.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** The SQL a shop runs every day, written as plain JDBC so every query is visible. */
public final class CatalogueQueries {

    private CatalogueQueries() {}

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE categories (
                id   int  PRIMARY KEY,
                name text NOT NULL
            );
            CREATE TABLE customers (
                id    bigint PRIMARY KEY,
                email text   NOT NULL
            );
            CREATE TABLE products (
                id          bigint PRIMARY KEY,
                sku         text   NOT NULL UNIQUE,
                category_id int    REFERENCES categories (id),   -- NULL until someone files the product
                price_paise bigint NOT NULL CHECK (price_paise >= 0)
            );
            CREATE TABLE orders (
                id          bigint      PRIMARY KEY,
                customer_id bigint      REFERENCES customers (id),   -- NULL for a guest checkout
                placed_at   timestamptz NOT NULL
            );
            CREATE TABLE order_lines (
                order_id   bigint NOT NULL REFERENCES orders (id),
                product_id bigint NOT NULL REFERENCES products (id),
                quantity   int    NOT NULL CHECK (quantity > 0),
                PRIMARY KEY (order_id, product_id)
            );
            """;
    // endregion schema

    public static void createSchema(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(SCHEMA);
        }
    }

    public record ProductRow(String sku, String category) {}

    // region inner-join
    /** Products with their category. An inner join keeps only rows that match on both sides. */
    public static List<ProductRow> categorised(Connection connection) throws SQLException {
        String sql = """
                SELECT p.sku, c.name
                FROM products p
                JOIN categories c ON c.id = p.category_id
                ORDER BY p.sku
                """;
        return productRows(connection, sql);
    }
    // endregion inner-join

    // region left-join
    /** Every product. A left join keeps each product, with NULL for the category when there is none. */
    public static List<ProductRow> allWithCategory(Connection connection) throws SQLException {
        String sql = """
                SELECT p.sku, c.name
                FROM products p
                LEFT JOIN categories c ON c.id = p.category_id
                ORDER BY p.sku
                """;
        return productRows(connection, sql);
    }
    // endregion left-join

    // region never-ordered
    /** Products nobody has ordered: NOT EXISTS keeps a product when the subquery finds no line for it. */
    public static List<String> neverOrdered(Connection connection) throws SQLException {
        String sql = """
                SELECT p.sku
                FROM products p
                WHERE NOT EXISTS (SELECT 1 FROM order_lines l WHERE l.product_id = p.id)
                ORDER BY p.sku
                """;
        return strings(connection, sql);
    }
    // endregion never-ordered

    public record Seller(String sku, long units) {}

    // region best-sellers
    /** Units sold per product, most first. GROUP BY makes one row per SKU, and SUM adds up its lines. */
    public static List<Seller> bestSellers(Connection connection, int limit) throws SQLException {
        String sql = """
                SELECT p.sku, SUM(l.quantity) AS units
                FROM order_lines l
                JOIN products p ON p.id = l.product_id
                GROUP BY p.sku
                ORDER BY units DESC, p.sku
                LIMIT ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            List<Seller> sellers = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    sellers.add(new Seller(rows.getString("sku"), rows.getLong("units")));
                }
            }
            return sellers;
        }
    }
    // endregion best-sellers

    public record CategoryLeader(String category, String sku, long units) {}

    // region top-per-category
    /**
     * The best seller in each category. A window function numbers the rows within each category without
     * collapsing them, so the outer query can keep number 1 from each.
     */
    public static List<CategoryLeader> leaderPerCategory(Connection connection) throws SQLException {
        String sql = """
                WITH units AS (
                    SELECT p.category_id, p.sku, SUM(l.quantity) AS units
                    FROM order_lines l
                    JOIN products p ON p.id = l.product_id
                    WHERE p.category_id IS NOT NULL
                    GROUP BY p.category_id, p.sku
                ), ranked AS (
                    SELECT category_id, sku, units,
                           ROW_NUMBER() OVER (PARTITION BY category_id ORDER BY units DESC, sku) AS place
                    FROM units
                )
                SELECT c.name, r.sku, r.units
                FROM ranked r
                JOIN categories c ON c.id = r.category_id
                WHERE r.place = 1
                ORDER BY c.name
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            List<CategoryLeader> leaders = new ArrayList<>();
            while (rows.next()) {
                leaders.add(new CategoryLeader(rows.getString("name"), rows.getString("sku"), rows.getLong("units")));
            }
            return leaders;
        }
    }
    // endregion top-per-category

    public record OrderRef(long id, OffsetDateTime placedAt) {}

    // region keyset
    /**
     * One page of orders, newest first. The next page starts after the last row of this one: the query
     * seeks to that point in the index instead of counting past every earlier row.
     */
    public static List<OrderRef> newestOrders(Connection connection, OrderRef after, int size) throws SQLException {
        String sql = after == null
                ? "SELECT id, placed_at FROM orders ORDER BY placed_at DESC, id DESC LIMIT ?"
                : """
                  SELECT id, placed_at FROM orders
                  WHERE (placed_at, id) < (?, ?)
                  ORDER BY placed_at DESC, id DESC
                  LIMIT ?
                  """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            if (after != null) {
                statement.setObject(index++, after.placedAt());
                statement.setLong(index++, after.id());
            }
            statement.setInt(index, size);
            return orderRefs(statement);
        }
    }
    // endregion keyset

    /** The same page with OFFSET, for comparison. */
    public static List<OrderRef> newestOrdersByOffset(Connection connection, int offset, int size) throws SQLException {
        String sql = "SELECT id, placed_at FROM orders ORDER BY placed_at DESC, id DESC OFFSET ? LIMIT ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, offset);
            statement.setInt(2, size);
            return orderRefs(statement);
        }
    }

    private static List<OrderRef> orderRefs(PreparedStatement statement) throws SQLException {
        List<OrderRef> page = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                page.add(new OrderRef(rows.getLong("id"), rows.getObject("placed_at", OffsetDateTime.class)));
            }
        }
        return page;
    }

    private static List<ProductRow> productRows(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            List<ProductRow> result = new ArrayList<>();
            while (rows.next()) {
                result.add(new ProductRow(rows.getString(1), rows.getString(2)));
            }
            return result;
        }
    }

    static List<String> strings(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            List<String> result = new ArrayList<>();
            while (rows.next()) {
                result.add(rows.getString(1));
            }
            return result;
        }
    }
}
