package dev.commercepath.commerce.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.commerce.catalogue.Product.Axis;
import dev.commercepath.commerce.catalogue.Product.Variant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProductTest {

    static Product trailRunner(Variant... variants) {
        return new Product("tr2", "Trail Runner 2", "Stride", "running shoes", EnumSet.of(Axis.SIZE, Axis.COLOUR),
                List.of(variants));
    }

    @Test
    void codesAndSkusAreKeptInOneCase() {
        Product product = trailRunner(new Variant(" tr2-blk-9 ", "9", "black", null));

        assertThat(product.code()).isEqualTo("TR2");
        assertThat(product.variants().getFirst().sku()).isEqualTo("TR2-BLK-9");
    }

    @Test
    void everyVariantHasAValueForEachAxisAndNoOther() {
        assertThatThrownBy(() -> trailRunner(new Variant("TR2-BLK", null, "black", null)))
                .hasMessage("TR2-BLK has no size, because TR2 varies by [SIZE, COLOUR]");

        assertThatThrownBy(() -> new Product("BOT1", "Steel Bottle", "Stride", "water bottles",
                Set.of(Axis.COLOUR), List.of(new Variant("BOT1-RED", "9", "red", null))))
                .hasMessage("BOT1-RED must not have a size, because BOT1 varies by [COLOUR]");
    }

    // region option-test
    @Test
    void twoVariantsCannotBeTheSameOption() {
        assertThatThrownBy(() -> trailRunner(
                new Variant("TR2-BLK-9", "9", "black", null), new Variant("TR2-BLACK-9", "9", "black", null)))
                .hasMessage("TR2 has two variants in size 9, colour black");
    }
    // endregion option-test

    @Test
    void anOptionWithNoSizeStillCountsAsOneOption() {
        assertThatThrownBy(() -> new Product("BOT1", "Steel Bottle", "Stride", "water bottles",
                Set.of(Axis.COLOUR), List.of(new Variant("BOT1-RED", null, "red", null),
                        new Variant("BOT1-RED-2", null, "red", null))))
                .hasMessage("BOT1 has two variants in size null, colour red");
    }

    @Test
    void aSkuIsListedOnce() {
        assertThatThrownBy(() -> trailRunner(
                new Variant("TR2-BLK-9", "9", "black", null), new Variant("tr2-blk-9", "10", "black", null)))
                .hasMessage("TR2 lists SKU TR2-BLK-9 twice");
    }

    @Test
    void aProductNeedsSomethingToSell() {
        assertThatThrownBy(() -> trailRunner()).hasMessage("TR2 has no variants");
    }
}
