package dev.commercepath.data.jpa;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/** A report in plain SQL, next to the JPA code: the same DataSource, the same transactions. */
public class OrderReports {

    private final JdbcTemplate jdbc;

    public OrderReports(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record BiggestOrder(String customer, long orderId, long totalPaise) {}

    // region report
    /**
     * Each customer's most expensive order. The query returns exactly the numbers the report shows: no
     * entities are loaded, nothing is tracked for changes, and it can be pasted into psql and EXPLAINed.
     */
    public List<BiggestOrder> biggestOrderPerCustomer() {
        String sql = """
                WITH totals AS (
                    SELECT o.customer, o.id, SUM(l.quantity * p.price_paise) AS total
                    FROM shop_orders o
                    JOIN order_lines l ON l.order_id = o.id
                    JOIN products p ON p.id = l.product_id
                    GROUP BY o.customer, o.id
                ), ranked AS (
                    SELECT customer, id, total,
                           ROW_NUMBER() OVER (PARTITION BY customer ORDER BY total DESC, id) AS place
                    FROM totals
                )
                SELECT customer, id, total FROM ranked WHERE place = 1 ORDER BY customer
                """;
        return jdbc.query(sql, (row, number) ->
                new BiggestOrder(row.getString("customer"), row.getLong("id"), row.getLong("total")));
    }
    // endregion report
}
