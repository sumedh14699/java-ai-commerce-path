package dev.commercepath.commerce.hybris;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Two copies of one catalogue, as in SAP Commerce: people edit "staged", the shop sells from "online", and a sync
 * job copies what changed, one way, from staged to online. Each product the job copies is stamped with the staged
 * change time it came from, so the next run copies only products whose staged row is different now.
 */
public final class CatalogSync {

    // region schema
    public static final String SCHEMA = """
            CREATE TABLE catalog_products (
                version     text NOT NULL CHECK (version IN ('staged', 'online')),
                code        text NOT NULL,
                name_en     text NOT NULL,
                name_hi     text,
                price_paise bigint NOT NULL CHECK (price_paise > 0),
                approval    text NOT NULL CHECK (approval IN ('CHECK', 'APPROVED', 'UNAPPROVED')),
                modified_at timestamptz NOT NULL,
                PRIMARY KEY (version, code)
            );

            -- one row per job and product: the staged change time it last copied
            CREATE TABLE sync_stamps (
                job         text NOT NULL,
                code        text NOT NULL,
                copied_from timestamptz NOT NULL,
                PRIMARY KEY (job, code)
            );
            """;
    // endregion schema

    // region model
    public enum Approval { CHECK, APPROVED, UNAPPROVED }

    /** A product as people edit it. The Hindi name may be missing. */
    public record Product(String code, String nameEn, String nameHi, long pricePaise, Approval approval) {

        public Product withPrice(long newPricePaise) {
            return new Product(code, nameEn, nameHi, newPricePaise, approval);
        }

        public Product withApproval(Approval newApproval) {
            return new Product(code, nameEn, nameHi, pricePaise, newApproval);
        }
    }

    /** A sync job. It copies every field, but Hindi names only if told to. */
    public record SyncJob(String name, boolean copyHindi) {}

    /** What a shopper sees. */
    public record ShopProduct(String code, String name, long pricePaise) {}
    // endregion model

    private final JdbcTemplate jdbc;

    public CatalogSync(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // region save
    /** Saves to staged. False, with the change time kept, if nothing differs. */
    public boolean save(Product p, Instant at) {
        return jdbc.update("""
                INSERT INTO catalog_products AS s
                    (version, code, name_en, name_hi, price_paise, approval, modified_at)
                VALUES ('staged', ?, ?, ?, ?, ?, ?)
                ON CONFLICT (version, code) DO UPDATE SET
                    name_en = EXCLUDED.name_en, name_hi = EXCLUDED.name_hi,
                    price_paise = EXCLUDED.price_paise, approval = EXCLUDED.approval,
                    modified_at = EXCLUDED.modified_at
                -- saving the same values again is not a change
                WHERE (s.name_en, s.name_hi, s.price_paise, s.approval)
                      IS DISTINCT FROM
                      (EXCLUDED.name_en, EXCLUDED.name_hi, EXCLUDED.price_paise, EXCLUDED.approval)
                """, p.code(), p.nameEn(), p.nameHi(), p.pricePaise(), p.approval().name(), utc(at)) == 1;
    }

    /** Deletes a product from staged. Online keeps it: this job never deletes. */
    public void delete(String code) {
        jdbc.update("DELETE FROM catalog_products WHERE version = 'staged' AND code = ?", code);
    }
    // endregion save

    // region sync
    /** Copies each staged product that changed since this job last copied it. */
    public int sync(SyncJob job) {
        return jdbc.update("""
                WITH changed AS (
                    SELECT s.*
                    FROM catalog_products s
                    LEFT JOIN sync_stamps t ON t.job = ? AND t.code = s.code
                    WHERE s.version = 'staged'
                      -- "different", not "later", so a slow clock still counts
                      AND t.copied_from IS DISTINCT FROM s.modified_at
                ), copied AS (
                    INSERT INTO catalog_products AS o
                        (version, code, name_en, name_hi, price_paise, approval, modified_at)
                    SELECT 'online', code, name_en, CASE WHEN ? THEN name_hi END,
                           price_paise, approval, modified_at
                    FROM changed
                    ON CONFLICT (version, code) DO UPDATE SET
                        name_en = EXCLUDED.name_en,
                        -- a field the job does not copy keeps its online value
                        name_hi = CASE WHEN ? THEN EXCLUDED.name_hi ELSE o.name_hi END,
                        price_paise = EXCLUDED.price_paise,
                        approval = EXCLUDED.approval,
                        modified_at = EXCLUDED.modified_at
                )
                -- the same rows the copy saw: one statement, one snapshot
                INSERT INTO sync_stamps (job, code, copied_from)
                SELECT ?, code, modified_at FROM changed
                ON CONFLICT (job, code) DO UPDATE SET copied_from = EXCLUDED.copied_from
                """, job.name(), job.copyHindi(), job.copyHindi(), job.name());
    }
    // endregion sync

    // region shop
    /** What the shop shows: the online copy, and only approved products. */
    public Optional<ShopProduct> find(String code, String language) {
        return jdbc.query("""
                SELECT code, CASE WHEN ? = 'hi' THEN coalesce(name_hi, name_en) ELSE name_en END,
                       price_paise
                FROM catalog_products
                WHERE version = 'online' AND code = ? AND approval = 'APPROVED'
                """, (row, n) -> new ShopProduct(row.getString(1), row.getString(2), row.getLong(3)),
                language, code).stream().findFirst();
    }
    // endregion shop

    private static OffsetDateTime utc(Instant at) {
        return OffsetDateTime.ofInstant(at, ZoneOffset.UTC);
    }
}
