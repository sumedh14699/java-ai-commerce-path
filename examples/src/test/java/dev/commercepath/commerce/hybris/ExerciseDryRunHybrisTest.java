package dev.commercepath.commerce.hybris;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.hybris.CatalogSync.Approval;
import dev.commercepath.commerce.hybris.CatalogSync.Product;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Temporary: a learner's answer to the exercise, written as the exercise words it, to check that the finish line
 * can be reached. The learner changes CatalogSync itself; here the changed copy lives in this test.
 */
@Testcontainers(disabledWithoutDocker = true)
class ExerciseDryRunHybrisTest {

    /** The learner's new SyncJob: a third setting, and the old two-argument constructor kept. */
    record SyncJob(String name, boolean copyHindi, boolean removeMissing) {
        SyncJob(String name, boolean copyHindi) {
            this(name, copyHindi, false);
        }
    }

    /** The learner's sync: the copy as before, then the removal, in one transaction. */
    static final class LearnerSync {
        final JdbcTemplate jdbc = HybrisDb.jdbc();
        final TransactionTemplate tx = new TransactionTemplate(new JdbcTransactionManager(HybrisDb.dataSource()));

        int sync(SyncJob job) {
            Integer copied = tx.execute(status -> {
                int n = new CatalogSync(jdbc).sync(new CatalogSync.SyncJob(job.name(), job.copyHindi()));
                if (job.removeMissing()) {
                    Integer staged = jdbc.queryForObject(
                            "SELECT count(*) FROM catalog_products WHERE version = 'staged'", Integer.class);
                    if (staged == null || staged == 0) {
                        // most likely a failed import, not a closed shop
                        throw new IllegalStateException("staged is empty: removing nothing");
                    }
                    jdbc.update("""
                            DELETE FROM catalog_products o
                            WHERE o.version = 'online'
                              AND NOT EXISTS (SELECT 1 FROM catalog_products s
                                              WHERE s.version = 'staged' AND s.code = o.code)""");
                    // a stamp left behind would stop the product coming back with the same time
                    jdbc.update("""
                            DELETE FROM sync_stamps t
                            WHERE t.job = ?
                              AND NOT EXISTS (SELECT 1 FROM catalog_products s
                                              WHERE s.version = 'staged' AND s.code = t.code)""", job.name());
                }
                return n;
            });
            return copied == null ? 0 : copied;
        }
    }

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final Product SHOE = new Product("TR2-BLK-9", "Trail Runner 2", null, 3_499_00, Approval.APPROVED);
    static final Product SOCKS = new Product("SOCK-3", "Socks", null, 499_00, Approval.APPROVED);

    final CatalogSync catalogue = HybrisDb.emptyCatalogue();
    final LearnerSync learner = new LearnerSync();

    @Test
    void finishLine() {
        SyncJob removing = new SyncJob("staged-to-online", true, true);
        catalogue.save(SHOE, NOON);
        catalogue.save(SOCKS, NOON);
        learner.sync(removing);

        // 1. deleted from staged: gone from online, with its stamp
        catalogue.delete("TR2-BLK-9");
        learner.sync(removing);
        assertThat(catalogue.find("TR2-BLK-9", "en")).isEmpty();
        assertThat(catalogue.find("SOCK-3", "en")).isPresent();
        assertThat(HybrisDb.jdbc().queryForObject("SELECT count(*) FROM sync_stamps", Integer.class)).isEqualTo(1);

        // 2. saved again with the same values and time: copied again
        catalogue.save(SHOE, NOON);
        assertThat(learner.sync(removing)).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "en")).isPresent();

        // 3. staged empty: nothing removed, and the reason given
        catalogue.delete("TR2-BLK-9");
        catalogue.delete("SOCK-3");
        assertThatThrownBy(() -> learner.sync(removing))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("staged is empty");
        assertThat(catalogue.find("SOCK-3", "en")).isPresent();
        assertThat(catalogue.find("TR2-BLK-9", "en")).isPresent();
    }

    @Test
    void withoutTheSettingNothingIsRemoved() {
        // 4. the two-argument constructor still means "never delete"
        SyncJob plain = new SyncJob("staged-to-online", true);
        catalogue.save(SHOE, NOON);
        learner.sync(plain);
        catalogue.delete("TR2-BLK-9");
        assertThat(learner.sync(plain)).isZero();
        assertThat(catalogue.find("TR2-BLK-9", "en")).isPresent();
    }
}
