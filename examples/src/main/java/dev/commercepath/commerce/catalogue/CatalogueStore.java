package dev.commercepath.commerce.catalogue;

import dev.commercepath.commerce.catalogue.Product.Variant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** The catalogue in PostgreSQL: products, their variants, and the price and stock copied in for filtering. */
public final class CatalogueStore {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE catalogue_products (
                code         text PRIMARY KEY,
                name         text NOT NULL,
                brand        text NOT NULL,
                category     text NOT NULL,
                search_words text NOT NULL,
                search       tsvector GENERATED ALWAYS AS (to_tsvector('english', search_words)) STORED
            );
            CREATE INDEX catalogue_products_search ON catalogue_products USING gin (search);

            CREATE TABLE catalogue_variants (
                sku          text PRIMARY KEY,
                product_code text NOT NULL REFERENCES catalogue_products,
                size         text,
                colour       text,
                barcode      text UNIQUE,
                CONSTRAINT one_variant_per_option UNIQUE NULLS NOT DISTINCT (product_code, size, colour)
            );

            CREATE TABLE variant_offers (
                sku         text PRIMARY KEY REFERENCES catalogue_variants,
                price_paise bigint NOT NULL CHECK (price_paise > 0),
                on_hand     integer NOT NULL CHECK (on_hand >= 0)
            );
            """;
    // endregion schema

    /** How many rows changed, and the products the database refused, with its reason. */
    public record Report(int rowsChanged, List<String> refused) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public CatalogueStore(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    // region save
    /** Saves each product with its variants in one transaction, so no search ever sees half a product. */
    public Report save(List<Product> products) {
        int changed = 0;
        List<String> refused = new ArrayList<>();
        for (Product product : products) {
            try {
                changed += Objects.requireNonNull(tx.execute(status -> write(product)));
            } catch (DataIntegrityViolationException refusal) {
                // the transaction has rolled back: this product is exactly as it was before the import
                refused.add(product.code() + ": " + refusal.getMostSpecificCause().getMessage());
            }
        }
        return new Report(changed, List.copyOf(refused));
    }

    private int write(Product product) {
        // the WHERE skips rows that would not change, so importing the same feed twice writes nothing
        int changed = jdbc.update("""
                INSERT INTO catalogue_products (code, name, brand, category, search_words)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (code) DO UPDATE
                SET name = excluded.name, brand = excluded.brand,
                    category = excluded.category, search_words = excluded.search_words
                WHERE (catalogue_products.name, catalogue_products.brand,
                       catalogue_products.category, catalogue_products.search_words)
                      IS DISTINCT FROM
                      (excluded.name, excluded.brand, excluded.category, excluded.search_words)""",
                product.code(), product.name(), product.brand(), product.category(), searchWords(product));
        for (Variant variant : product.variants()) {
            changed += jdbc.update("""
                    INSERT INTO catalogue_variants (sku, product_code, size, colour, barcode)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT (sku) DO UPDATE
                    SET product_code = excluded.product_code, size = excluded.size,
                        colour = excluded.colour, barcode = excluded.barcode
                    WHERE (catalogue_variants.product_code, catalogue_variants.size,
                           catalogue_variants.colour, catalogue_variants.barcode)
                          IS DISTINCT FROM
                          (excluded.product_code, excluded.size, excluded.colour, excluded.barcode)""",
                    variant.sku(), product.code(), variant.size(), variant.colour(), variant.barcode());
        }
        return changed;
    }

    /** What text search can match: the product's own fields plus every colour it comes in. */
    static String searchWords(Product product) {
        TreeSet<String> colours = new TreeSet<>();
        product.variants().forEach(variant -> {
            if (variant.colour() != null) {
                colours.add(variant.colour());
            }
        });
        List<String> words = new ArrayList<>(List.of(product.name(), product.brand(), product.category()));
        words.addAll(colours);
        return String.join(" ", words);
    }
    // endregion save

    /** Price and stock belong to their own services. This copy is only for filtering search results. */
    public void offer(String sku, long pricePaise, int onHand) {
        jdbc.update("""
                INSERT INTO variant_offers (sku, price_paise, on_hand) VALUES (?, ?, ?)
                ON CONFLICT (sku) DO UPDATE SET price_paise = excluded.price_paise, on_hand = excluded.on_hand""",
                sku, pricePaise, onHand);
    }
}
