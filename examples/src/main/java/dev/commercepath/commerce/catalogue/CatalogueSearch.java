package dev.commercepath.commerce.catalogue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Search over products, with filters that every one of them must meet on the same variant. */
public final class CatalogueSearch {

    /** What the shopper asked for. Every filter is optional; {@code null} means "any". */
    public record Query(String words, String brand, String size, String colour, Long maxPricePaise,
            boolean inStockOnly) {

        public static Query words(String words) {
            return new Query(words, null, null, null, null, false);
        }

        public Query brand(String brand) {
            return new Query(words, brand, size, colour, maxPricePaise, inStockOnly);
        }

        public Query size(String size) {
            return new Query(words, brand, size, colour, maxPricePaise, inStockOnly);
        }

        public Query colour(String colour) {
            return new Query(words, brand, size, colour, maxPricePaise, inStockOnly);
        }

        public Query under(long pricePaise) {
            return new Query(words, brand, size, colour, pricePaise, inStockOnly);
        }

        public Query inStock() {
            return new Query(words, brand, size, colour, maxPricePaise, true);
        }
    }

    /** A product in the results, priced from its cheapest variant that meets the filters. */
    public record Hit(String code, String name, String brand, long fromPricePaise) {}

    /** One page of results, and how many products each size would give. */
    public record Page(List<Hit> hits, Map<String, Long> sizes) {}

    private static final RowMapper<Hit> HIT = (row, n) -> new Hit(row.getString("code"), row.getString("name"),
            row.getString("brand"), row.getLong("from_price"));

    private final JdbcTemplate jdbc;

    public CatalogueSearch(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** SQL conditions joined by AND, with their values kept apart so they are always sent as parameters. */
    private record Where(List<String> conditions, List<Object> values) {

        Where() {
            this(new ArrayList<>(), new ArrayList<>());
        }

        Where and(String condition, Object... conditionValues) {
            conditions.add(condition);
            values.addAll(Arrays.asList(conditionValues));
            return this;
        }

        String sql() {
            return conditions.isEmpty() ? "TRUE" : String.join(" AND ", conditions);
        }
    }

    // region search
    /**
     * A product code or SKU goes straight to its product. Anything else is a text search.
     */
    public Page search(Query query, int limit) {
        String typed = query.words() == null ? "" : query.words().strip();
        if (!typed.isEmpty() && !typed.contains(" ")) {
            // "tr-2", "TR2" and "tr2" are one code;
            // text search would read "TR-2" as "tr" and minus two
            String code = typed.toUpperCase(Locale.ROOT).replace("-", "");
            // each half of the UNION reads a unique index on the same expression
            Where exact = products(query).and("""
                    p.code IN (SELECT code FROM catalogue_products WHERE replace(code, '-', '') = ?
                               UNION
                               SELECT product_code FROM catalogue_variants WHERE replace(sku, '-', '') = ?)""",
                    code, code);
            Page page = page(query, exact, "p.code", List.of(), limit);
            if (!page.hits().isEmpty()) {
                return page;
            }
        }
        if (typed.isEmpty()) {
            return page(query, products(query), "p.code", List.of(), limit);
        }
        Where text = products(query).and("p.search @@ websearch_to_tsquery('english', ?)", typed);
        String rank = "ts_rank(p.search, websearch_to_tsquery('english', ?)) DESC, p.code";
        return page(query, text, rank, List.of(typed), limit);
    }

    private Page page(Query query, Where products, String order, List<Object> orderValues, int limit) {
        Where variants = variants(query, true);
        // LATERAL runs the variant query once for each product:
        // one row per product, so LIMIT counts products
        String sql = """
                SELECT p.code, p.name, p.brand, best.from_price
                FROM catalogue_products p
                CROSS JOIN LATERAL (
                    SELECT min(o.price_paise) AS from_price
                    FROM catalogue_variants v JOIN variant_offers o ON o.sku = v.sku
                    WHERE v.product_code = p.code AND %s
                ) best
                WHERE best.from_price IS NOT NULL AND %s
                ORDER BY %s
                LIMIT ?""".formatted(variants.sql(), products.sql(), order);
        List<Object> values = new ArrayList<>(variants.values());
        values.addAll(products.values());
        values.addAll(orderValues);
        values.add(limit);
        List<Hit> hits = jdbc.query(sql, HIT, values.toArray());
        return new Page(hits, sizes(query, products));
    }

    /**
     * Conditions on the product row. The SQL text is fixed; only values come from the
     * shopper.
     */
    private static Where products(Query query) {
        Where where = new Where();
        if (query.brand() != null) {
            where.and("p.brand = ?", query.brand());
        }
        return where;
    }

    /** Conditions that one variant, v, must meet together with its offer, o. */
    private static Where variants(Query query, boolean withSize) {
        Where where = new Where();
        if (withSize && query.size() != null) {
            where.and("v.size = ?", query.size());
        }
        if (query.colour() != null) {
            where.and("v.colour = ?", query.colour());
        }
        if (query.maxPricePaise() != null) {
            where.and("o.price_paise <= ?", query.maxPricePaise());
        }
        if (query.inStockOnly()) {
            where.and("o.on_hand > 0");
        }
        return where;
    }
    // endregion search

    // region sizes
    /**
     * For each size, how many products the shopper would see on choosing it, every other
     * filter kept.
     */
    private Map<String, Long> sizes(Query query, Where products) {
        // leave out the size filter, or every size but the chosen one would count zero
        Where variants = variants(query, false);
        String sql = """
                SELECT v.size, count(DISTINCT p.code) AS products
                FROM catalogue_products p
                JOIN catalogue_variants v ON v.product_code = p.code
                JOIN variant_offers o ON o.sku = v.sku
                WHERE v.size IS NOT NULL AND %s AND %s
                GROUP BY v.size
                ORDER BY v.size::numeric""".formatted(variants.sql(), products.sql());
        List<Object> values = new ArrayList<>(variants.values());
        values.addAll(products.values());
        Map<String, Long> sizes = new LinkedHashMap<>();
        // every size here is a UK number: the feed cleaner accepts nothing else
        jdbc.query(sql, row -> {
            sizes.put(row.getString("size"), row.getLong("products"));
        }, values.toArray());
        return sizes;
    }
    // endregion sizes
}
