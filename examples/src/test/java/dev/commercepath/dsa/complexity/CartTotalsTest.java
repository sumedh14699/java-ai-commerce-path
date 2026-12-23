package dev.commercepath.dsa.complexity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import dev.commercepath.dsa.complexity.CartTotals.CartLine;
import dev.commercepath.dsa.complexity.CartTotals.Product;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The same cart and catalogue are used by the visualizer test in tests/unit/algorithms/complexity.test.ts. */
class CartTotalsTest {

    private static final List<Product> CATALOGUE = List.of(
            new Product("CAP-1", 49_900),
            new Product("BAG-2", 1_29_900),
            new Product("TEE-4", 79_900),
            new Product("RUN-9", 3_49_900),
            new Product("SOCK-7", 19_900));

    @Test
    void bothVersionsAgree() {
        List<CartLine> cart = List.of(new CartLine("RUN-9", 1), new CartLine("SOCK-7", 3), new CartLine("CAP-1", 2));
        long expected = 3_49_900 + 3 * 19_900 + 2 * 49_900;
        assertThat(CartTotals.totalNested(cart, CATALOGUE)).isEqualTo(expected);
        assertThat(CartTotals.totalIndexed(cart, CATALOGUE)).isEqualTo(expected);
    }

    @Test
    void countsComparisonsByPositionInTheCatalogue() {
        List<CartLine> cart = List.of(new CartLine("RUN-9", 1), new CartLine("SOCK-7", 3), new CartLine("CAP-1", 2));
        assertThat(CartTotals.nestedComparisons(cart, CATALOGUE)).isEqualTo(4 + 5 + 1);
    }

    @Test
    void handlesAnEmptyCart() {
        assertThat(CartTotals.totalNested(List.of(), CATALOGUE)).isZero();
        assertThat(CartTotals.totalIndexed(List.of(), CATALOGUE)).isZero();
        assertThat(CartTotals.nestedComparisons(List.of(), CATALOGUE)).isZero();
    }

    @Test
    void handlesOneLine() {
        List<CartLine> cart = List.of(new CartLine("TEE-4", 1));
        assertThat(CartTotals.totalIndexed(cart, CATALOGUE)).isEqualTo(79_900);
    }

    @Test
    void handlesTheSameSkuOnSeveralLines() {
        List<CartLine> cart = List.of(new CartLine("CAP-1", 1), new CartLine("CAP-1", 1));
        assertThat(CartTotals.totalNested(cart, CATALOGUE)).isEqualTo(2 * 49_900);
        assertThat(CartTotals.totalIndexed(cart, CATALOGUE)).isEqualTo(2 * 49_900);
    }

    @Test
    void rejectsUnknownSkus() {
        List<CartLine> cart = List.of(new CartLine("NOPE-0", 1));
        assertThatThrownBy(() -> CartTotals.totalNested(cart, CATALOGUE)).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> CartTotals.totalIndexed(cart, CATALOGUE)).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void refusesToOverflowInsteadOfReturningAWrongTotal() {
        List<CartLine> cart = List.of(new CartLine("BIG", Integer.MAX_VALUE));
        List<Product> catalogue = List.of(new Product("BIG", Long.MAX_VALUE / 2));
        assertThatThrownBy(() -> CartTotals.totalIndexed(cart, catalogue)).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void theNestedLoopDoesCTimesMComparisonsInTheWorstCase() {
        List<Product> catalogue = catalogue(1_000);
        // Every line asks for the last product: each scan reads the whole catalogue.
        List<CartLine> cart = IntStream.range(0, 50).mapToObj(i -> new CartLine("SKU-999", 1)).toList();
        assertThat(CartTotals.nestedComparisons(cart, catalogue)).isEqualTo(50L * 1_000);
    }

    // region scale
    @Test
    void theIndexedVersionHandlesALargeCatalogueQuickly() {
        List<Product> catalogue = catalogue(200_000);
        Random random = new Random(1);
        List<CartLine> cart = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            cart.add(new CartLine("SKU-" + random.nextInt(200_000), 1));
        }
        // About 210,000 steps. The nested loop would need up to 2,000,000,000 comparisons.
        long total = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> CartTotals.totalIndexed(cart, catalogue));
        assertThat(total).isPositive();
        assertThat(CartTotals.totalNested(cart.subList(0, 20), catalogue))
                .isEqualTo(CartTotals.totalIndexed(cart.subList(0, 20), catalogue));
    }
    // endregion scale

    private static List<Product> catalogue(int size) {
        return IntStream.range(0, size).mapToObj(i -> new Product("SKU-" + i, 100L + i)).toList();
    }
}
