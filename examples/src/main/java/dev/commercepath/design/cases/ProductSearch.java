package dev.commercepath.design.cases;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Product search with PostgreSQL's own full-text search: no second system to keep in step. */
public final class ProductSearch {

    // region schema
    public static final String SCHEMA = """
            CREATE EXTENSION IF NOT EXISTS pg_trgm;
            CREATE TABLE products (
                sku         text PRIMARY KEY,
                title       text NOT NULL,
                description text NOT NULL DEFAULT '',
                price_paise bigint NOT NULL,
                in_stock    boolean NOT NULL,
                search      tsvector GENERATED ALWAYS AS (
                                setweight(to_tsvector('english', title), 'A')
                                || setweight(to_tsvector('english', description), 'B')) STORED
            );
            CREATE INDEX products_search ON products USING gin (search);
            CREATE INDEX products_title_trigrams ON products USING gin (title gin_trgm_ops);
            """;
    // endregion schema

    public record Hit(String sku, String title, long pricePaise) {}

    private static final RowMapper<Hit> HIT =
            (row, n) -> new Hit(row.getString("sku"), row.getString("title"), row.getLong("price_paise"));

    private final JdbcTemplate jdbc;

    public ProductSearch(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // region search
    /** Words in any order and any form ("shoe" finds "shoes"), best matches first, in stock and within budget. */
    public List<Hit> search(String userInput, long maxPricePaise, int limit) {
        List<Hit> hits = jdbc.query("""
                SELECT sku, title, price_paise
                FROM products, websearch_to_tsquery('english', ?) AS query
                WHERE search @@ query AND in_stock AND price_paise <= ?
                ORDER BY ts_rank(search, query) DESC, sku
                LIMIT ?""", HIT, userInput, maxPricePaise, limit);
        return hits.isEmpty() ? similarTitles(userInput, maxPricePaise, limit) : hits;
    }

    /** No word matched, so perhaps a typo: compare the input with each stretch of each title, letter by letter. */
    List<Hit> similarTitles(String userInput, long maxPricePaise, int limit) {
        return jdbc.query("""
                SELECT sku, title, price_paise
                FROM products
                WHERE ? <% title AND in_stock AND price_paise <= ?
                ORDER BY word_similarity(?, title) DESC, sku
                LIMIT ?""", HIT, userInput, maxPricePaise, userInput, limit);
    }
    // endregion search
}
