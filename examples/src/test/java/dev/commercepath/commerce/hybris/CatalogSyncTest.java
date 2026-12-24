package dev.commercepath.commerce.hybris;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.hybris.CatalogSync.Approval;
import dev.commercepath.commerce.hybris.CatalogSync.Product;
import dev.commercepath.commerce.hybris.CatalogSync.ShopProduct;
import dev.commercepath.commerce.hybris.CatalogSync.SyncJob;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class CatalogSyncTest {

    static final Instant NOON = Instant.parse("2026-12-25T06:30:00Z");
    static final SyncJob JOB = new SyncJob("staged-to-online", true);
    static final Product SHOE =
            new Product("TR2-BLK-9", "Trail Runner 2", "ट्रेल रनर 2", 3_499_00, Approval.APPROVED);
    static final Product SOCKS = new Product("SOCK-3", "Running socks, 3 pairs", null, 499_00, Approval.CHECK);

    final CatalogSync catalogue = HybrisDb.emptyCatalogue();

    // region first-sync
    @Test
    void theShopSellsWhatWasCopiedAndApproved() {
        catalogue.save(SHOE, NOON);
        catalogue.save(SOCKS, NOON);
        assertThat(catalogue.find("TR2-BLK-9", "en")).isEmpty();

        assertThat(catalogue.sync(JOB)).isEqualTo(2);

        assertThat(catalogue.find("TR2-BLK-9", "en"))
                .contains(new ShopProduct("TR2-BLK-9", "Trail Runner 2", 3_499_00));
        assertThat(catalogue.find("TR2-BLK-9", "hi")).map(ShopProduct::name).contains("ट्रेल रनर 2");
        // copied, but still waiting for approval
        assertThat(HybrisDb.onlinePrice("SOCK-3")).isEqualTo(499_00);
        assertThat(catalogue.find("SOCK-3", "en")).isEmpty();
        assertThat(catalogue.sync(JOB)).isZero();
    }
    // endregion first-sync

    // region changes
    @Test
    void onlyAProductThatChangedIsCopiedAgain() {
        catalogue.save(SHOE, NOON);
        catalogue.save(SOCKS, NOON);
        catalogue.sync(JOB);

        assertThat(catalogue.save(SHOE.withPrice(2_999_00), NOON.plus(Duration.ofHours(1)))).isTrue();
        // staged is not what the shop sells
        assertThat(catalogue.find("TR2-BLK-9", "en")).map(ShopProduct::pricePaise).contains(3_499_00L);

        assertThat(catalogue.sync(JOB)).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "en")).map(ShopProduct::pricePaise).contains(2_999_00L);

        // saving the same values again changes nothing, so there is nothing to copy
        assertThat(catalogue.save(SHOE.withPrice(2_999_00), NOON.plus(Duration.ofHours(2)))).isFalse();
        assertThat(catalogue.sync(JOB)).isZero();
    }

    @Test
    void anEditFromAServerWhoseClockIsBehindIsStillCopied() {
        catalogue.save(SHOE, NOON.plus(Duration.ofMinutes(5)));
        catalogue.sync(JOB);

        // a server two minutes behind saves a later edit with an earlier time
        catalogue.save(SHOE.withPrice(3_299_00), NOON.plus(Duration.ofMinutes(3)));

        assertThat(catalogue.sync(JOB)).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "en")).map(ShopProduct::pricePaise).contains(3_299_00L);
    }
    // endregion changes

    // region approval
    @Test
    void approvalIsCopiedLikeAnyOtherField() {
        catalogue.save(SOCKS, NOON);
        catalogue.sync(JOB);
        catalogue.save(SOCKS.withApproval(Approval.APPROVED), NOON.plus(Duration.ofMinutes(10)));
        assertThat(catalogue.find("SOCK-3", "en")).isEmpty();

        catalogue.sync(JOB);
        assertThat(catalogue.find("SOCK-3", "en")).isPresent();

        // withdrawing it in staged hides nothing until the next sync
        catalogue.save(SOCKS.withApproval(Approval.UNAPPROVED), NOON.plus(Duration.ofMinutes(20)));
        assertThat(catalogue.find("SOCK-3", "en")).isPresent();
        catalogue.sync(JOB);
        assertThat(catalogue.find("SOCK-3", "en")).isEmpty();
    }
    // endregion approval

    // region jobs
    @Test
    void eachJobKeepsItsOwnStamps() {
        catalogue.save(SHOE, NOON);
        SyncJob englishOnly = new SyncJob("english-only", false);

        assertThat(catalogue.sync(englishOnly)).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "hi")).map(ShopProduct::name).contains("Trail Runner 2");

        // another job has never copied this product, so it does
        assertThat(catalogue.sync(JOB)).isEqualTo(1);
        assertThat(catalogue.find("TR2-BLK-9", "hi")).map(ShopProduct::name).contains("ट्रेल रनर 2");
        assertThat(catalogue.sync(englishOnly)).isZero();
    }
    // endregion jobs
}
