package dev.commercepath.commerce.agentic;

import dev.commercepath.commerce.agentic.MandateRules.Checkout;
import dev.commercepath.commerce.agentic.MandateRules.Decision;
import dev.commercepath.commerce.agentic.MandateRules.Line;
import dev.commercepath.commerce.agentic.MandateRules.Mandate;
import dev.commercepath.commerce.orders.OrderBook;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The shop's side of a purchase made by someone else's agent. The shop prices every checkout itself, keeps it
 * unchanged, and lets one mandate buy one checkout, placing the order in the same transaction.
 */
public final class AgentCheckout {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE shop_prices (
                sku              text PRIMARY KEY,
                category         text NOT NULL,
                unit_price_paise bigint NOT NULL CHECK (unit_price_paise > 0)
            );

            CREATE TABLE mandates (
                id              text PRIMARY KEY,
                shopper_id      text NOT NULL,
                agent_id        text NOT NULL,
                limit_paise     bigint NOT NULL CHECK (limit_paise > 0),
                ask_above_paise bigint NOT NULL CHECK (ask_above_paise >= 0),
                categories      text[] NOT NULL,
                expires_at      timestamptz NOT NULL,
                used_for        text  -- the one checkout it bought
            );

            CREATE SEQUENCE checkout_numbers;
            CREATE TABLE checkouts (
                id          text PRIMARY KEY,
                agent_id    text NOT NULL,
                total_paise bigint NOT NULL
            );
            CREATE TABLE checkout_lines (
                checkout_id      text NOT NULL REFERENCES checkouts,
                sku              text NOT NULL,
                category         text NOT NULL,
                quantity         integer NOT NULL CHECK (quantity > 0),
                unit_price_paise bigint NOT NULL,
                PRIMARY KEY (checkout_id, sku)
            );

            -- a shopper's yes to one checkout, given in the shop's own app
            CREATE TABLE shopper_approvals (
                checkout_id text NOT NULL REFERENCES checkouts,
                shopper_id  text NOT NULL,
                approved_at timestamptz NOT NULL,
                -- keyed by both: one person's yes must not block another's
                PRIMARY KEY (checkout_id, shopper_id)
            );
            """;
    // endregion schema

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final OrderBook orders;

    public AgentCheckout(JdbcTemplate jdbc, TransactionTemplate tx, OrderBook orders) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.orders = orders;
    }

    // region shopper
    /** The shopper sets up a mandate in the shop's own app, signed in. */
    public void grant(Mandate m) {
        jdbc.update("""
                INSERT INTO mandates
                VALUES (?, ?, ?, ?, ?, string_to_array(?, ','), ?, NULL)""",
                m.id(), m.shopperId(), m.agentId(), m.limitPaise(), m.askAbovePaise(),
                String.join(",", new TreeSet<>(m.categories())), utc(m.expiresAt()));
    }

    /** The shopper's yes to one checkout, from the shop's app, not the agent. */
    public void approveByShopper(String checkoutId, String shopperId, Instant at) {
        jdbc.update("""
                INSERT INTO shopper_approvals VALUES (?, ?, ?)
                ON CONFLICT DO NOTHING""", checkoutId, shopperId, utc(at));
    }
    // endregion shopper

    // region quote
    /** Prices a cart from the shop's own list. The agent sends SKUs and counts. */
    public Checkout quote(String agentId, Map<String, Integer> quantities) {
        return tx.execute(status -> {
            List<Line> lines = new ArrayList<>();
            for (var item : new TreeMap<>(quantities).entrySet()) {
                lines.add(jdbc.queryForObject("""
                        SELECT sku, category, unit_price_paise
                        FROM shop_prices WHERE sku = ?""",
                        (row, n) -> new Line(row.getString(1), row.getString(2),
                                item.getValue(), row.getLong(3)),
                        item.getKey()));
            }
            long total = lines.stream().mapToLong(Line::totalPaise)
                    .reduce(0, Math::addExact);
            String id = "C-" + jdbc.queryForObject(
                    "SELECT nextval('checkout_numbers')", Long.class);
            jdbc.update("INSERT INTO checkouts VALUES (?, ?, ?)", id, agentId, total);
            for (Line line : lines) {
                jdbc.update("INSERT INTO checkout_lines VALUES (?, ?, ?, ?, ?)", id,
                        line.sku(), line.category(), line.quantity(),
                        line.unitPricePaise());
            }
            return new Checkout(id, agentId, lines, total);
        });
    }
    // endregion quote

    // region complete
    public Decision complete(String checkoutId, String mandateId, String agentId,
                             Instant now) {
        return tx.execute(status -> {
            // FOR UPDATE: completions that use one mandate take turns
            List<Granted> found = jdbc.query(
                    "SELECT * FROM mandates WHERE id = ? FOR UPDATE",
                    AgentCheckout::granted, mandateId);
            Optional<Checkout> priced = find(checkoutId);
            if (found.isEmpty() || priced.isEmpty()) {
                return new Decision.Refused("unknown mandate or checkout");
            }
            Mandate mandate = found.getFirst().mandate();
            String usedFor = found.getFirst().usedFor();
            Checkout checkout = priced.get();
            if (checkoutId.equals(usedFor) && mandate.agentId().equals(agentId)) {
                // a retry after a lost reply: the same answer, no second order
                return new Decision.Approved(checkoutId, checkout.totalPaise());
            }
            if (usedFor != null) {
                return new Decision.Refused(
                        "this mandate already bought " + usedFor);
            }
            Optional<String> moved = priceMoved(checkout);
            if (moved.isPresent()) {
                return new Decision.Refused(moved.get() + ": quote again");
            }

            Decision decision = MandateRules.check(mandate, checkout, agentId, now);
            if (decision instanceof Decision.NeedsShopper
                    && approvedBy(checkoutId, mandate.shopperId())) {
                decision = new Decision.Approved(checkoutId, checkout.totalPaise());
            }
            if (decision instanceof Decision.Approved) {
                // the claim and the order commit together, or not at all
                jdbc.update("UPDATE mandates SET used_for = ? WHERE id = ?",
                        checkoutId, mandateId);
                orders.place("AG-" + checkoutId, checkout.totalPaise());
            }
            return decision;
        });
    }
    // endregion complete

    /** The checkout as the shop priced it, read back from its own tables. */
    public Optional<Checkout> find(String checkoutId) {
        List<Line> lines = jdbc.query("""
                SELECT sku, category, quantity, unit_price_paise
                FROM checkout_lines WHERE checkout_id = ? ORDER BY sku""",
                (row, n) -> new Line(row.getString(1), row.getString(2), row.getInt(3), row.getLong(4)),
                checkoutId);
        return jdbc.query("SELECT id, agent_id, total_paise FROM checkouts WHERE id = ?",
                (row, n) -> new Checkout(row.getString(1), row.getString(2), lines, row.getLong(3)),
                checkoutId).stream().findFirst();
    }

    private Optional<String> priceMoved(Checkout checkout) {
        for (Line line : checkout.lines()) {
            List<Long> current = jdbc.queryForList("SELECT unit_price_paise FROM shop_prices WHERE sku = ?",
                    Long.class, line.sku());
            if (current.isEmpty() || current.getFirst() != line.unitPricePaise()) {
                return Optional.of("the price of " + line.sku() + " changed since " + checkout.id());
            }
        }
        return Optional.empty();
    }

    private boolean approvedBy(String checkoutId, String shopperId) {
        return !jdbc.queryForList("SELECT 1 FROM shopper_approvals WHERE checkout_id = ? AND shopper_id = ?",
                Integer.class, checkoutId, shopperId).isEmpty();
    }

    private record Granted(Mandate mandate, String usedFor) {}

    private static Granted granted(ResultSet row, int n) throws SQLException {
        Array categories = row.getArray("categories");
        Mandate mandate = new Mandate(row.getString("id"), row.getString("shopper_id"), row.getString("agent_id"),
                row.getLong("limit_paise"), row.getLong("ask_above_paise"),
                Set.of((String[]) categories.getArray()),
                row.getObject("expires_at", OffsetDateTime.class).toInstant());
        return new Granted(mandate, row.getString("used_for"));
    }

    private static OffsetDateTime utc(Instant at) {
        return OffsetDateTime.ofInstant(at, ZoneOffset.UTC);
    }
}
