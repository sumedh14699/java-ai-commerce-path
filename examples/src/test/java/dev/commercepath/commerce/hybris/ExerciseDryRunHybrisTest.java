package dev.commercepath.commerce.hybris;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.hybris.CatalogSync.Approval;
import dev.commercepath.commerce.hybris.CatalogSync.Product;
import dev.commercepath.commerce.hybris.CatalogSync.SyncJob;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Temporary: a learner's answer to the exercise, to check that the finish line can be reached. */
@Testcontainers(disabledWithoutDocker = true)
class ExerciseDryRunHybrisTest {

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final SyncJob JOB = new SyncJob("staged-to-online", true);
    static final Product SHOE = new Product("TR2-BLK-9", "Trail Runner 2", null, 3_499_00, Approval.APPROVED);
    static final Product SOCKS = new Product("SOCK-3", "Socks", null, 499_00, Approval.APPROVED);

    final CatalogSync catalogue = HybrisDb.emptyCatalogue();
    final JdbcTemplate jdbc = HybrisDb.jdbc();
    final TransactionTemplate tx = new TransactionTemplate(new JdbcTransactionManager(HybrisDb.dataSource()));

    int removeMissing(String job) {
        Integer removed = tx.execute(status -> {
            Integer staged = jdbc.queryForObject(
                    "SELECT count(*) FROM catalog_products WHERE version = 'staged'", Integer.class);
            if (staged == null || staged == 0) {
                throw new IllegalStateException("staged is empty: refusing to empty the shop");
            }
            int gone = jdbc.update("""
                    DELETE FROM catalog_products o
                    WHERE o.version = 'online'
                      AND NOT EXISTS (SELECT 1 FROM catalog_products s
                                      WHERE s.version = 'staged' AND s.code = o.code)""");
            jdbc.update("""
                    DELETE FROM sync_stamps t
                    WHERE t.job = ?
                      AND NOT EXISTS (SELECT 1 FROM catalog_products s
                                      WHERE s.version = 'staged' AND s.code = t.code)""", job);
            return gone;
        });
        return removed == null ? 0 : removed;
    }

    @Test
    void finishLine() {
        catalogue.save(SHOE, NOON);
        catalogue.save(SOCKS, NOON);
        catalogue.sync(JOB);

        catalogue.delete("TR2-BLK-9");
        catalogue.sync(JOB);
        assertThat(removeMissing(JOB.name())).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "en")).isEmpty();
        assertThat(catalogue.find("SOCK-3", "en")).isPresent();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sync_stamps", Integer.class)).isEqualTo(1);

        // brought back later: copied again, because its stamp went with it
        catalogue.save(SHOE, NOON);
        assertThat(catalogue.sync(JOB)).isEqualTo(1);

        catalogue.delete("TR2-BLK-9");
        catalogue.delete("SOCK-3");
        assertThatThrownBy(() -> removeMissing(JOB.name())).isInstanceOf(IllegalStateException.class);
        assertThat(catalogue.find("SOCK-3", "en")).isPresent();
    }
}
