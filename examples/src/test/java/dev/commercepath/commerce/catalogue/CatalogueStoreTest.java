package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.catalogue.CatalogueStore.Report;
import dev.commercepath.commerce.catalogue.FeedCleaner.FeedRow;
import dev.commercepath.commerce.catalogue.Product.Axis;
import dev.commercepath.commerce.catalogue.Product.Variant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class CatalogueStoreTest {

    final CatalogueStore store = CatalogueDb.emptyStore();
    final JdbcTemplate jdbc = CatalogueDb.jdbc();

    static final List<FeedRow> FEED = List.of(
            new FeedRow(2, "TR2-BLK-9", "TR2", "Trail Runner 2", "Stride", "Footwear > Running", "UK 9", "black",
                    null),
            new FeedRow(3, "TR2-NVY-9", "TR2", "Trail Runner 2", "Stride", "Footwear > Running", "UK 9",
                    "Navy Blue", null));

    @Test
    void savesProductsWithTheirVariantsAndSearchWords() {
        Report report = store.save(FeedCleaner.clean(FEED).products());

        assertThat(report).isEqualTo(new Report(3, List.of()));
        assertThat(jdbc.queryForObject("SELECT search_words FROM catalogue_products WHERE code = 'TR2'",
                String.class)).isEqualTo("Trail Runner 2 Stride running shoes black navy");
        assertThat(jdbc.queryForList("SELECT sku FROM catalogue_variants ORDER BY sku", String.class))
                .containsExactly("TR2-BLK-9", "TR2-NVY-9");
    }

    // region again-test
    @Test
    void savingTheSameFeedAgainChangesNoRows() {
        store.save(FeedCleaner.clean(FEED).products());

        Report again = store.save(FeedCleaner.clean(FEED).products());

        assertThat(again).isEqualTo(new Report(0, List.of()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catalogue_variants", Integer.class)).isEqualTo(2);
    }
    // endregion again-test

    @Test
    void aChangedFieldRewritesOnlyItsRow() {
        store.save(FeedCleaner.clean(FEED).products());
        List<FeedRow> renamed = FEED.stream().map(row -> new FeedRow(row.line(), row.sku(), row.style(),
                "Trail Runner 2 GTX", row.brand(), row.category(), row.size(), row.colour(), row.barcode())).toList();

        Report report = store.save(FeedCleaner.clean(renamed).products());

        assertThat(report.rowsChanged()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT name FROM catalogue_products", String.class))
                .isEqualTo("Trail Runner 2 GTX");
    }

    // region left-out-test
    @Test
    void aVariantLeftOutOfTheFeedStaysListedAndSearchable() {
        store.save(FeedCleaner.clean(FEED).products());

        // the next feed has no navy row: sold out, perhaps, or the row was rejected
        Report report = store.save(FeedCleaner.clean(FEED.subList(0, 1)).products());

        assertThat(report).isEqualTo(new Report(0, List.of()));
        assertThat(jdbc.queryForList("SELECT sku FROM catalogue_variants ORDER BY sku", String.class))
                .containsExactly("TR2-BLK-9", "TR2-NVY-9");
        assertThat(jdbc.queryForObject("SELECT search_words FROM catalogue_products", String.class))
                .endsWith("black navy");
    }
    // endregion left-out-test

    // region move-test
    @Test
    void aFeedCannotMoveASkuToAnotherProduct() {
        store.save(FeedCleaner.clean(FEED).products());
        // a typo in the style column puts the navy SKU under a new product
        Product typo = new Product("TR3", "Trail Runner 3", "Stride", "running shoes",
                EnumSet.of(Axis.SIZE, Axis.COLOUR), List.of(new Variant("TR2-NVY-9", "9", "navy", null)));

        Report report = store.save(List.of(typo));

        assertThat(report.refused()).containsExactly("TR3: TR2-NVY-9 belongs to TR2, and a feed cannot move it to TR3");
        assertThat(jdbc.queryForList("SELECT code FROM catalogue_products", String.class)).containsExactly("TR2");
    }
    // endregion move-test

    @Test
    void codesThatDifferOnlyByHyphensCannotBothExist() {
        store.save(FeedCleaner.clean(FEED).products());
        Product lookalike = new Product("TR-2", "Trail Runner 2", "Stride", "running shoes",
                EnumSet.of(Axis.SIZE, Axis.COLOUR), List.of(new Variant("TR-2-BLK-10", "10", "black", null)));

        assertThat(store.save(List.of(lookalike)).refused()).singleElement().asString()
                .contains("catalogue_products_plain_code");
    }

    @Test
    void aRefusedProductIsLeftExactlyAsItWas() {
        store.save(FeedCleaner.clean(FEED).products());
        // the supplier renamed the product and gave its black size 9 a new SKU
        Product changed = new Product("TR2", "Trail Runner 2 GTX", "Stride", "running shoes",
                EnumSet.of(Axis.SIZE, Axis.COLOUR), List.of(new Variant("TR2-BLACK-9", "9", "black", null)));
        Product bottle = new Product("BOT1", "Steel Bottle", "Stride", "water bottles", Set.of(Axis.COLOUR),
                List.of(new Variant("BOT1-RED", null, "red", null)));

        Report report = store.save(List.of(changed, bottle));

        assertThat(report.refused()).singleElement().asString()
                .startsWith("TR2: ")
                .contains("one_variant_per_option")
                .contains("(TR2, 9, black) already exists");
        // the name change was in the same transaction, so it rolled back too
        assertThat(jdbc.queryForObject("SELECT name FROM catalogue_products WHERE code = 'TR2'", String.class))
                .isEqualTo("Trail Runner 2");
        // the bottle had its own transaction
        assertThat(report.rowsChanged()).isEqualTo(2);
    }
}
