package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.commerce.catalogue.FeedCleaner.FeedRow;
import dev.commercepath.commerce.catalogue.FeedCleaner.Rejection;
import dev.commercepath.commerce.catalogue.FeedCleaner.Result;
import dev.commercepath.commerce.catalogue.Product.Variant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FeedCleanerTest {

    static FeedRow shoe(int line, String sku, String size, String colour) {
        return new FeedRow(line, sku, "TR2", "Trail Runner 2", "Stride", "Footwear > Running", size, colour, null);
    }

    // region sizes-test
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "UK 9    | 9", "uk9 | 9", "9 UK | 9", "9 | 9", "9.0 | 9",
        "9.5 | 9.5", "9½ | 9.5", "9 ½ | 9.5", "9 1/2 | 9.5", "UK 10½ | 10.5", "3 | 3", "13 | 13"})
    void oneSizeHowEverItIsWritten(String raw, String size) {
        List<String> problems = new ArrayList<>();

        assertThat(FeedCleaner.shoeSize(raw, problems)).isEqualTo(size);
        assertThat(problems).isEmpty();
    }
    // endregion sizes-test

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "EU 43 | size 'EU 43' is not a UK size",
        "9,5   | size '9,5' is not a UK size",
        "11/2  | size '11/2' is not a UK size",
        "91    | size '91' is outside the shop's range, UK 3 to 13",
        "13.5  | size '13.5' is outside the shop's range, UK 3 to 13",
        "2     | size '2' is outside the shop's range, UK 3 to 13"})
    void sizesTheShopCannotReadAreRefusedNotGuessed(String raw, String problem) {
        List<String> problems = new ArrayList<>();

        assertThat(FeedCleaner.shoeSize(raw, problems)).isNull();
        assertThat(problems).containsExactly(problem);
    }

    @Test
    void tidyMakesTheSameTextTheSameString() {
        // "e" followed by a combining acute accent, a no-break space, a tab and a byte order mark
        String typed = "\uFEFFCafe\u0301\u00A0Runner\t 2 ";

        assertThat(FeedCleaner.tidy(typed)).isEqualTo("Caf\u00E9 Runner 2");
        assertThat(FeedCleaner.tidy(" \u200B ")).isNull();
    }

    @Test
    void tidyKeepsTheJoinersThatIndianScriptsUse() {
        // Devanagari "ka", virama, zero-width joiner, "ssa": the joiner changes how the letters are drawn
        String name = "\u0915\u094D\u200D\u0937";

        assertThat(FeedCleaner.tidy(name)).isEqualTo(name);
    }

    @Test
    void synonymsBecomeTheShopsColour() {
        Result result = FeedCleaner.clean(List.of(
                shoe(2, "TR2-BLK-9", "9", "BLK"),
                shoe(3, "TR2-NVY-9", "9", "Navy Blue"),
                shoe(4, "TR2-GRY-9", "9", "gray")));

        assertThat(result.rejections()).isEmpty();
        assertThat(result.products().getFirst().variants()).extracting(Variant::colour)
                .containsExactly("black", "navy", "grey");
    }

    @Test
    void rowsOfOneStyleBecomeOneProduct() {
        Result result = FeedCleaner.clean(List.of(
                shoe(2, "tr2-blk-9", "UK 9", "black"),
                shoe(3, "tr2-blk-10", "UK 10", "black"),
                new FeedRow(4, "BOT1-RED", "bot1", "Steel Bottle", "Stride", "Accessories>Bottles", null, "red",
                        "0890123456789")));

        assertThat(result.rejections()).isEmpty();
        assertThat(result.products()).extracting(Product::code).containsExactly("TR2", "BOT1");
        assertThat(result.products().getFirst().variants()).extracting(Variant::sku, Variant::size)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("TR2-BLK-9", "9"),
                        org.assertj.core.groups.Tuple.tuple("TR2-BLK-10", "10"));
        assertThat(result.products().get(1).variants().getFirst().barcode()).isEqualTo("0890123456789");
    }

    // region row-test
    @Test
    void aRowWithProblemsIsRejectedWithAllOfThem() {
        FeedRow row = new FeedRow(7, "TR2-X", "TR2", " ", "Stride", "Footwear > Running", "EU 43", "Sunset Haze",
                "8.90123E+12");

        Result result = FeedCleaner.clean(List.of(row));

        assertThat(result.products()).isEmpty();
        assertThat(result.rejections()).containsExactly(new Rejection(List.of(7), List.of(
                "name is missing",
                "size 'EU 43' is not a UK size",
                "colour 'Sunset Haze' is not in the shop's colour list",
                "barcode '8.90123E+12' is not all digits")));
    }
    // endregion row-test

    @Test
    void anUnknownCategoryIsNotGuessed() {
        FeedRow row = new FeedRow(5, "SK-1", "SK", "Ankle Socks", "Stride", "Accessories > Socks", "M", "white",
                null);

        assertThat(FeedCleaner.clean(List.of(row)).rejections()).containsExactly(
                new Rejection(List.of(5), List.of("category 'Accessories > Socks' has no shop category")));
    }

    @Test
    void aValueForAnAxisTheCategoryDoesNotHaveIsAMistake() {
        FeedRow bottle = new FeedRow(3, "BOT1-RED", "BOT1", "Steel Bottle", "Stride", "Accessories > Bottles", "9",
                "red", null);

        assertThat(FeedCleaner.clean(List.of(bottle)).rejections().getFirst().problems())
                .containsExactly("water bottles have no size, but this row gives '9'");
    }

    @Test
    void aRepeatedSkuOrBarcodeRejectsTheLaterRow() {
        Result result = FeedCleaner.clean(List.of(
                new FeedRow(2, "TR2-BLK-9", "TR2", "Trail Runner 2", "Stride", "Footwear > Running", "9", "black",
                        "0890123456789"),
                shoe(3, "tr2-blk-9", "10", "black"),
                new FeedRow(4, "TR2-BLK-11", "TR2", "Trail Runner 2", "Stride", "Footwear > Running", "11",
                        "black", "0890 1234 56789")));

        assertThat(result.products().getFirst().variants()).extracting(Variant::sku).containsExactly("TR2-BLK-9");
        assertThat(result.rejections()).containsExactly(
                new Rejection(List.of(3), List.of("SKU TR2-BLK-9 is already on line 2")),
                new Rejection(List.of(4), List.of("barcode 0890123456789 is already on line 2")));
    }

    // region disagree-test
    @Test
    void rowsThatDisagreeHoldBackTheWholeProduct() {
        Result result = FeedCleaner.clean(List.of(
                shoe(2, "TR2-BLK-9", "9", "black"),
                new FeedRow(3, "TR2-BLK-10", "TR2", "Trail Runner 2", "Stride Sports", "Footwear > Running", "10",
                        "black", null),
                shoe(4, "TR2-BLACK-9", "UK 9", "blk")));

        assertThat(result.products()).isEmpty();
        assertThat(result.rejections()).containsExactly(new Rejection(List.of(2, 3, 4),
                List.of("the rows disagree on brand: Stride / Stride Sports")));
    }
    // endregion disagree-test

    @Test
    void twoSkusForOneOptionHoldBackTheProduct() {
        Result result = FeedCleaner.clean(List.of(
                shoe(2, "TR2-BLK-9", "9", "black"),
                shoe(3, "TR2-BLACK-9", "UK 9", "blk")));

        assertThat(result.products()).isEmpty();
        assertThat(result.rejections()).containsExactly(new Rejection(List.of(2, 3),
                List.of("TR2 has two variants in size 9, colour black")));
    }

    @Test
    void goodProductsStillImportWhenOthersAreRejected() {
        Result result = FeedCleaner.clean(List.of(
                shoe(2, "TR2-BLK-9", "9", "black"),
                shoe(3, "TR2-BLK-10", "EU 44", "black"),
                new FeedRow(4, "BOT1-RED", "BOT1", "Steel Bottle", "Stride", "Accessories > Bottles", null, "red",
                        null)));

        assertThat(result.products()).extracting(Product::code).containsExactly("TR2", "BOT1");
        assertThat(result.rejections()).extracting(Rejection::lines).containsExactly(List.of(3));
    }

    @Test
    void anEmptyFeedGivesNothing() {
        assertThat(FeedCleaner.clean(List.of())).isEqualTo(new Result(List.of(), List.of()));
    }
}
