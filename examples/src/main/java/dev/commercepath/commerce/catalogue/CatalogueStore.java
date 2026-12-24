package dev.commercepath.commerce.catalogue;

import dev.commercepath.commerce.catalogue.Product.Variant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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
                search_words text NOT NULL DEFAULT '',
                search       tsvector GENERATED ALWAYS AS (to_tsvector('english', search_words)) STORED
            );
            CREATE INDEX catalogue_products_search ON catalogue_products USING gin (search);
            -- "TR-2" and "TR2" are one code to a shopper, so they cannot be two products
            CREATE UNIQUE INDEX catalogue_products_plain_code ON catalogue_products (replace(code, '-', ''));

            CREATE TABLE catalogue_variants (
                sku          text PRIMARY KEY,
                product_code text NOT NULL REFERENCES catalogue_products,
                size         text,
                colour       text,
                barcode      text UNIQUE,
                CONSTRAINT one_variant_per_option UNIQUE NULLS NOT DISTINCT (product_code, size, colour)
            );
            CREATE UNIQUE INDEX catalogue_variants_plain_sku ON catalogue_variants (replace(sku, '-', ''));

            CREATE TABLE variant_offers (
                sku         text PRIMARY KEY REFERENCES catalogue_variants,
                price_paise bigint NOT NULL CHECK (price_paise > 0),
                on_hand     integer NOT NULL CHECK (on_hand >= 0)
            );
            """;
    // endregion schema

    /** How many product and variant rows the feed changed, and the products refused, each with its reason. */
    public record Report(int rowsChanged, List<String> refused) {}

    /** A change the import will not make on its own: a person has to decide. */
    static final class Refused extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Refused(String reason) {
            super(reason);
        }
    }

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
            } catch (Refused refusal) {
                refused.add(product.code() + ": " + refusal.getMessage());
            }
        }
        return new Report(changed, List.copyOf(refused));
    }

    private int write(Product product) {
        // the WHERE skips rows that would not change, so importing the same feed twice writes nothing
        int changed = jdbc.update("""
                INSERT INTO catalogue_products (code, name, brand, category) VALUES (?, ?, ?, ?)
                ON CONFLICT (code) DO UPDATE
                SET name = excluded.name, brand = excluded.brand, category = excluded.category
                WHERE (catalogue_products.name, catalogue_products.brand, catalogue_products.category)
                      IS DISTINCT FROM (excluded.name, excluded.brand, excluded.category)""",
                product.code(), product.name(), product.brand(), product.category());
        for (Variant variant : product.variants()) {
            List<String> owner = jdbc.queryForList("SELECT product_code FROM catalogue_variants WHERE sku = ?",
                    String.class, variant.sku());
            // a SKU that changes product is more often a typo in the feed than a real move
            if (!owner.isEmpty() && !owner.getFirst().equals(product.code())) {
                throw new Refused(variant.sku() + " belongs to " + owner.getFirst()
                        + ", and a feed cannot move it to " + product.code());
            }
            changed += jdbc.update("""
                    INSERT INTO catalogue_variants (sku, product_code, size, colour, barcode)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT (sku) DO UPDATE
                    SET size = excluded.size, colour = excluded.colour, barcode = excluded.barcode
                    WHERE (catalogue_variants.size, catalogue_variants.colour, catalogue_variants.barcode)
                          IS DISTINCT FROM (excluded.size, excluded.colour, excluded.barcode)""",
                    variant.sku(), product.code(), variant.size(), variant.colour(), variant.barcode());
        }
        refreshSearchWords(product);
        return changed;
    }

    /**
     * What text search can match: the product's own fields and every colour it is stored in, read back after the
     * upserts. A variant this feed left out is still stored and still on sale, so its colour stays searchable.
     */
    private void refreshSearchWords(Product product) {
        List<String> colours = jdbc.queryForList("""
                SELECT DISTINCT colour FROM catalogue_variants
                WHERE product_code = ? AND colour IS NOT NULL ORDER BY colour""", String.class, product.code());
        List<String> words = new ArrayList<>(List.of(product.name(), product.brand(), product.category()));
        words.addAll(colours);
        String text = String.join(" ", words);
        jdbc.update("UPDATE catalogue_products SET search_words = ? WHERE code = ? AND search_words <> ?",
                text, product.code(), text);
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
