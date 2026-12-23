package dev.commercepath.dsa.backtracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.backtracking.BundleFinder.Bundle;
import dev.commercepath.dsa.backtracking.BundleFinder.Product;
import dev.commercepath.dsa.backtracking.BundleFinder.Result;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BundleFinderTest {

    // region usage
    private static final List<List<Product>> SLOTS = List.of(
        List.of(new Product("PHONE-PLUS", 14_999_00), new Product("PHONE-BASIC", 9_999_00)),
        List.of(new Product("CASE-LEATHER", 1_299_00), new Product("CASE-CLEAR", 299_00)),
        List.of(new Product("CHARGER-65W", 2_499_00), new Product("CHARGER-20W", 999_00)));

    @Test
    void findsBundlesWithinBudgetCheapestChoicesFirst() {
        Result result = BundleFinder.within(SLOTS, 13_000_00, 10);
        assertThat(result.bundles()).extracting(Bundle::totalPaise)
            .containsExactly(11_297_00L, 12_797_00L, 12_297_00L);
        assertThat(result.bundles().get(0).items()).extracting(Product::sku)
            .containsExactly("PHONE-BASIC", "CASE-CLEAR", "CHARGER-20W");
        // No branch starting with PHONE-PLUS is tried: with the cheapest case and charger it is ₹16,297.
        assertThat(result.branchesTried()).isEqualTo(6);
    }
    // endregion usage

    @Test
    void handlesLimitsEmptySlotsAndBadInput() {
        assertThat(BundleFinder.within(SLOTS, 13_000_00, 1).bundles()).hasSize(1);
        assertThat(BundleFinder.within(SLOTS, 13_000_00, 0).bundles()).isEmpty();
        assertThat(BundleFinder.within(SLOTS, 1_000_00, 10).bundles()).isEmpty();
        assertThat(BundleFinder.within(List.of(List.of(), List.of(new Product("A", 1))), 10, 5).bundles()).isEmpty();
        assertThat(BundleFinder.within(List.of(List.of(new Product("A", 5), new Product("B", 5))), 5, 5).bundles())
            .extracting(b -> b.items().get(0).sku()).containsExactly("A", "B");      // equal prices in SKU order
        assertThatThrownBy(() -> BundleFinder.within(List.of(), 10, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BundleFinder.within(SLOTS, -1, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Product("X", -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void agreesWithTryingEveryCombination() {
        Random random = new Random(67);
        for (int round = 0; round < 500; round++) {
            List<List<Product>> slots = randomSlots(random, 1 + random.nextInt(4), 1 + random.nextInt(4));
            long budget = random.nextInt(300);
            int limit = random.nextInt(12);
            assertThat(BundleFinder.within(slots, budget, limit).bundles()).isEqualTo(everyCombination(slots, budget, limit));
        }
    }

    @Test
    void prunesMostOfAMillionAndAHalfCombinations() {
        Random random = new Random(71);
        List<List<Product>> slots = randomSlots(random, 8, 6);            // 6^8 = 1,679,616 full bundles
        long cheapest = slots.stream().mapToLong(s -> s.stream().mapToLong(Product::pricePaise).min().orElse(0)).sum();
        long budget = cheapest + 60;
        Result result = BundleFinder.within(slots, budget, Integer.MAX_VALUE);
        assertThat(result.bundles()).isEqualTo(everyCombination(slots, budget, Integer.MAX_VALUE));
        long partials = 0;
        for (int depth = 1, width = 6; depth <= 8; depth++, width *= 6) {
            partials += width;                                           // 6 + 36 + ... + 6^8
        }
        assertThat(result.branchesTried()).isLessThan(partials / 10);
    }

    private static List<List<Product>> randomSlots(Random random, int slots, int options) {
        List<List<Product>> out = new ArrayList<>();
        for (int s = 0; s < slots; s++) {
            List<Product> slot = new ArrayList<>();
            for (int o = 0; o < options; o++) {
                slot.add(new Product("S" + s + "-" + o, random.nextInt(100)));
            }
            out.add(slot);
        }
        return out;
    }

    /** Every combination in the same order the search uses, filtered by budget, then cut to the limit. */
    private static List<Bundle> everyCombination(List<List<Product>> slots, long budget, int limit) {
        List<List<Product>> sorted = new ArrayList<>();
        for (List<Product> slot : slots) {
            List<Product> copy = new ArrayList<>(slot);
            copy.sort(Comparator.comparingLong(Product::pricePaise).thenComparing(Product::sku));
            sorted.add(copy);
        }
        List<Bundle> within = new ArrayList<>();
        product(sorted, 0, 0, new ArrayList<>(), budget, within);
        return within.stream().limit(limit).toList();
    }

    /** Visits every full combination; keeps only those within budget, so memory stays small. */
    private static void product(List<List<Product>> slots, int i, long total, List<Product> path, long budget, List<Bundle> out) {
        if (i == slots.size()) {
            if (total <= budget) {
                out.add(new Bundle(List.copyOf(path), total));
            }
            return;
        }
        for (Product p : slots.get(i)) {
            path.add(p);
            product(slots, i + 1, total + p.pricePaise(), path, budget, out);
            path.remove(path.size() - 1);
        }
    }
}
