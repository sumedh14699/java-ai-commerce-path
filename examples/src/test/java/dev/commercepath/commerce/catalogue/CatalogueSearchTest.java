package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.catalogue.CatalogueSearch.Hit;
import dev.commercepath.commerce.catalogue.CatalogueSearch.Page;
import dev.commercepath.commerce.catalogue.CatalogueSearch.Query;
import dev.commercepath.commerce.catalogue.Product.Axis;
import dev.commercepath.commerce.catalogue.Product.Variant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class CatalogueSearchTest {

    final CatalogueSearch search = new CatalogueSearch(CatalogueDb.jdbc());

    /** Shared with the pitfall tests, so both look at the same small shop. */
    static void smallShop() {
        CatalogueStore store = CatalogueDb.emptyStore();
        Set<Axis> shoes = EnumSet.of(Axis.SIZE, Axis.COLOUR);
        store.save(List.of(
                new Product("TR2", "Trail Runner 2", "Stride", "running shoes", shoes, List.of(
                        new Variant("TR2-BLK-9", "9", "black", null),
                        new Variant("TR2-BLK-10", "10", "black", null))),
                new Product("RD5", "Road Racer 5", "Stride", "running shoes", shoes, List.of(
                        new Variant("RD5-NVY-9", "9", "navy", null),
                        new Variant("RD5-BLK-9", "9", "black", null),
                        new Variant("RD5-BLK-10", "10", "black", null))),
                new Product("UP3", "Ridge 3", "Up", "running shoes", shoes, List.of(
                        new Variant("UP3-RED-9", "9", "red", null))),
                new Product("WK1", "City Walker", "Paceline", "walking shoes", shoes, List.of(
                        new Variant("WK1-GRY-9", "9", "grey", null))),
                new Product("BOT1", "Steel Bottle", "Stride", "water bottles", Set.of(Axis.COLOUR), List.of(
                        new Variant("BOT1-RED", null, "red", null)))));
        // size 9 of the Trail Runner is sold out; its size 10 is not
        store.offer("TR2-BLK-9", 3_499_00, 0);
        store.offer("TR2-BLK-10", 3_499_00, 4);
        store.offer("RD5-NVY-9", 4_299_00, 3);
        store.offer("RD5-BLK-9", 3_999_00, 1);
        store.offer("RD5-BLK-10", 3_999_00, 0);
        store.offer("UP3-RED-9", 3_799_00, 2);
        store.offer("WK1-GRY-9", 2_499_00, 5);
        store.offer("BOT1-RED", 799_00, 10);
    }

    @BeforeEach
    void shop() {
        smallShop();
    }

    static List<String> codes(Page page) {
        return page.hits().stream().map(Hit::code).toList();
    }

    // region same-variant-test
    @Test
    void everyFilterHoldsOnTheSameVariant() {
        Page page = search.search(Query.words("running shoes").size("9").inStock(), 10);

        // the Trail Runner has stock, and it has a size 9, but not stock in size 9
        assertThat(codes(page)).containsExactly("RD5", "UP3");
    }
    // endregion same-variant-test

    @Test
    void thePriceShownIsTheCheapestVariantThatMeetsTheFilters() {
        Page anyColour = search.search(Query.words("road racer").size("9").inStock(), 10);
        Page navy = search.search(Query.words("road racer").size("9").colour("navy").inStock(), 10);

        assertThat(anyColour.hits()).containsExactly(new Hit("RD5", "Road Racer 5", "Stride", 3_999_00));
        assertThat(navy.hits()).containsExactly(new Hit("RD5", "Road Racer 5", "Stride", 4_299_00));
    }

    // region sizes-test
    @Test
    void sizeCountsLeaveOutTheirOwnFilterAndCountProducts() {
        Page page = search.search(Query.words("running shoes").size("9").inStock(), 10);

        // size 10 still shows, so the shopper can switch;
        // the Road Racer counts once in size 9, not twice
        assertThat(page.sizes()).containsExactly(Map.entry("9", 2L), Map.entry("10", 1L));
    }
    // endregion sizes-test

    @Test
    void withinABudget() {
        Page page = search.search(Query.words("running shoes").under(4_000_00).inStock(), 10);

        assertThat(page.hits()).containsExactly(
                new Hit("RD5", "Road Racer 5", "Stride", 3_999_00),
                new Hit("TR2", "Trail Runner 2", "Stride", 3_499_00),
                new Hit("UP3", "Ridge 3", "Up", 3_799_00));
    }

    // region code-test
    @Test
    void aCodeOrSkuGoesStraightToItsProduct() {
        assertThat(codes(search.search(Query.words("rd5-blk-9"), 10))).containsExactly("RD5");
        assertThat(codes(search.search(Query.words(" tr2 "), 10))).containsExactly("TR2");
        assertThat(codes(search.search(Query.words("TR-2"), 10))).containsExactly("TR2");
        assertThat(codes(search.search(Query.words("rd5blk9"), 10))).containsExactly("RD5");
    }
    // endregion code-test

    @Test
    void wordsMatchOtherFormsAndColours() {
        // "shoe" finds "shoes", and "runner" finds the Trail Runner
        assertThat(codes(search.search(Query.words("running shoe"), 10))).containsExactly("RD5", "TR2", "UP3");
        assertThat(codes(search.search(Query.words("runner"), 10))).containsExactly("TR2");
        assertThat(codes(search.search(Query.words("red"), 10))).containsExactly("BOT1", "UP3");
        assertThat(codes(search.search(Query.words("grey walking shoes"), 10))).containsExactly("WK1");
    }

    @Test
    void noWordsListsWhatMeetsTheFilters() {
        Page page = search.search(Query.words(null).size("10").inStock(), 10);

        assertThat(codes(page)).containsExactly("TR2");
    }

    @Test
    void theLimitCountsProductsNotVariants() {
        Page page = search.search(Query.words(null).size("9"), 2);

        assertThat(codes(page)).containsExactly("RD5", "TR2");
    }

    // region brand-test
    @Test
    void theBrandFilterFindsABrandThatTextSearchCannot() {
        assertThat(codes(search.search(Query.words(null).brand("Up"), 10))).containsExactly("UP3");
    }
    // endregion brand-test
}
