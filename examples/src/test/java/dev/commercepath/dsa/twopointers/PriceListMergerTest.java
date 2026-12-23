package dev.commercepath.dsa.twopointers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.twopointers.PriceListMerger.PriceEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The same lists are merged by the visualizer test in tests/unit/algorithms/two-pointers.test.ts. */
class PriceListMergerTest {

    private static PriceEntry p(String sku, long price) {
        return new PriceEntry(sku, price);
    }

    @Test
    void keepsTheLowerPriceAndEveryOtherSku() {
        List<PriceEntry> base = List.of(p("BAG-2", 129_900), p("CAP-1", 49_900), p("RUN-9", 349_900));
        List<PriceEntry> promo = List.of(p("CAP-1", 39_900), p("RUN-9", 399_900), p("TEE-4", 59_900));
        assertThat(PriceListMerger.lowestPrices(base, promo)).containsExactly(
                p("BAG-2", 129_900), p("CAP-1", 39_900), p("RUN-9", 349_900), p("TEE-4", 59_900));
    }

    @Test
    void handlesEmptyLists() {
        List<PriceEntry> one = List.of(p("A", 1));
        assertThat(PriceListMerger.lowestPrices(List.of(), List.of())).isEmpty();
        assertThat(PriceListMerger.lowestPrices(one, List.of())).containsExactly(p("A", 1));
        assertThat(PriceListMerger.lowestPrices(List.of(), one)).containsExactly(p("A", 1));
    }

    @Test
    void keepsTheBasePriceOnATie() {
        assertThat(PriceListMerger.lowestPrices(List.of(p("A", 5)), List.of(p("A", 5)))).containsExactly(p("A", 5));
    }

    @Test
    void rejectsUnsortedOrRepeatedSkus() {
        assertThatThrownBy(() -> PriceListMerger.lowestPrices(List.of(p("B", 1), p("A", 1)), List.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("base");
        assertThatThrownBy(() -> PriceListMerger.lowestPrices(List.of(), List.of(p("A", 1), p("A", 2))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("promo");
    }

    @Test
    void agreesWithAMapBasedMergeOnLargeRandomLists() {
        Random random = new Random(21);
        TreeMap<String, Long> base = new TreeMap<>();
        TreeMap<String, Long> promo = new TreeMap<>();
        for (int i = 0; i < 50_000; i++) {
            base.put("SKU-%06d".formatted(random.nextInt(100_000)), 100L + random.nextInt(10_000));
            promo.put("SKU-%06d".formatted(random.nextInt(100_000)), 100L + random.nextInt(10_000));
        }
        TreeMap<String, Long> expected = new TreeMap<>(base);
        promo.forEach((sku, price) -> expected.merge(sku, price, Math::min));

        List<PriceEntry> merged = PriceListMerger.lowestPrices(entries(base), entries(promo));
        assertThat(merged).isEqualTo(entries(expected));
    }

    private static List<PriceEntry> entries(Map<String, Long> prices) {
        List<PriceEntry> list = new ArrayList<>();
        prices.forEach((sku, price) -> list.add(p(sku, price)));
        return list;
    }
}
