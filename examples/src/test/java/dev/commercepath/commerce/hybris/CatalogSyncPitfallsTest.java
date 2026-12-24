package dev.commercepath.commerce.hybris;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.hybris.CatalogSync.Approval;
import dev.commercepath.commerce.hybris.CatalogSync.Product;
import dev.commercepath.commerce.hybris.CatalogSync.ShopProduct;
import dev.commercepath.commerce.hybris.CatalogSync.SyncJob;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class CatalogSyncPitfallsTest {

    static final SyncJob JOB = new SyncJob("staged-to-online", true);
    static final Product SHOE =
            new Product("TR2-BLK-9", "Trail Runner 2", "ट्रेल रनर 2", 3_499_00, Approval.APPROVED);
    static final Product SANDALS =
            new Product("SND-BRN-8", "Leather sandals", "चमड़े की सैंडल", 1_899_00, Approval.APPROVED);

    final CatalogSync catalogue = HybrisDb.emptyCatalogue();

    /** A time today in India. */
    static Instant at(String hhmm) {
        return OffsetDateTime.parse("2026-12-25T" + hhmm + ":00+05:30").toInstant();
    }

    // region edited-job
    @Test
    void anEditedJobDoesNotCopyProductsItCopiedBefore() {
        catalogue.save(SHOE, at("10:00"));
        catalogue.save(SANDALS, at("10:00"));
        catalogue.sync(new SyncJob("staged-to-online", false));

        // someone edits the job to copy Hindi names as well
        SyncJob edited = new SyncJob("staged-to-online", true);
        assertThat(catalogue.sync(edited)).isZero();
        assertThat(catalogue.find("TR2-BLK-9", "hi")).map(ShopProduct::name).contains("Trail Runner 2");

        // SAP's advice: change the product, then change it back
        catalogue.save(SHOE.withPrice(3_498_00), at("10:01"));
        catalogue.save(SHOE, at("10:02"));
        assertThat(catalogue.sync(edited)).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "hi")).map(ShopProduct::name).contains("ट्रेल रनर 2");
        // the product nobody touched still has no Hindi name online
        assertThat(catalogue.find("SND-BRN-8", "hi")).map(ShopProduct::name).contains("Leather sandals");
    }
    // endregion edited-job

    // region watermark
    /** The common shortcut: copy what changed after the last run started. */
    static final class WatermarkSync {
        private Instant lastRun = Instant.EPOCH;

        int run(Instant startedAt) {
            int copied = HybrisDb.jdbc().update("""
                    INSERT INTO catalog_products
                        (version, code, name_en, name_hi, price_paise, approval, modified_at)
                    SELECT 'online', code, name_en, name_hi, price_paise, approval, modified_at
                    FROM catalog_products
                    WHERE version = 'staged' AND modified_at > ?
                    ON CONFLICT (version, code) DO UPDATE SET
                        name_en = EXCLUDED.name_en, name_hi = EXCLUDED.name_hi,
                        price_paise = EXCLUDED.price_paise, approval = EXCLUDED.approval,
                        modified_at = EXCLUDED.modified_at
                    """, OffsetDateTime.ofInstant(lastRun, ZoneOffset.UTC));
            lastRun = startedAt;
            return copied;
        }
    }

    /** Saves in a transaction of its own that the test commits later. */
    static CatalogSync editorIn(Connection editor) throws SQLException {
        editor.setAutoCommit(false);
        return new CatalogSync(new JdbcTemplate(new SingleConnectionDataSource(editor, true)));
    }

    @Test
    void aWatermarkMissesAnEditThatCommitsDuringTheRun() throws SQLException {
        WatermarkSync watermark = new WatermarkSync();
        catalogue.save(SHOE, at("11:00"));
        watermark.run(at("11:30"));

        try (Connection editor = HybrisDb.dataSource().getConnection()) {
            // timed 12:00, when its transaction began, as SQL's now() would be
            editorIn(editor).save(SHOE.withPrice(2_999_00), at("12:00"));
            // a run starts at 12:01; the edit is not committed, so it cannot see it
            assertThat(watermark.run(at("12:01"))).isZero();
            editor.commit();
        }

        // 12:00 is not after 12:01: the edit is never copied
        assertThat(watermark.run(at("12:30"))).isZero();
        assertThat(HybrisDb.onlinePrice("TR2-BLK-9")).isEqualTo(3_499_00);
    }

    @Test
    void aStampCopiesItOnTheNextRun() throws SQLException {
        catalogue.save(SHOE, at("11:00"));
        catalogue.sync(JOB);

        try (Connection editor = HybrisDb.dataSource().getConnection()) {
            editorIn(editor).save(SHOE.withPrice(2_999_00), at("12:00"));
            assertThat(catalogue.sync(JOB)).isZero();
            editor.commit();
        }

        // the staged row differs from the stamp, whatever its time
        assertThat(catalogue.sync(JOB)).isEqualTo(1);
        assertThat(HybrisDb.onlinePrice("TR2-BLK-9")).isEqualTo(2_999_00);
    }
    // endregion watermark

    // region deleted
    @Test
    void aProductDeletedFromStagedIsStillSoldOnline() {
        catalogue.save(SHOE, at("09:00"));
        catalogue.sync(JOB);

        catalogue.delete("TR2-BLK-9");

        assertThat(catalogue.sync(JOB)).isZero();
        assertThat(catalogue.find("TR2-BLK-9", "en")).isPresent();
    }
    // endregion deleted
}
