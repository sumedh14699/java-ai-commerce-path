package dev.commercepath.dsa.greedy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.greedy.WarehouseAllocator.Plan;
import dev.commercepath.dsa.greedy.WarehouseAllocator.Warehouse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WarehouseAllocatorTest {

    // region usage
    private static final List<Warehouse> WAREHOUSES = List.of(
            new Warehouse("mumbai", Set.of("shoes", "socks", "cap", "bag")),
            new Warehouse("delhi", Set.of("shoes", "socks", "bottle")),
            new Warehouse("chennai", Set.of("cap", "bag", "watch")));
    private static final Set<String> ORDER = Set.of("shoes", "socks", "cap", "bag", "bottle", "watch");

    @Test
    void greedySendsOneParcelTooMany() {
        // Mumbai holds the most, so greedy takes it first. Bottle and watch are then in two other places.
        Plan greedy = WarehouseAllocator.mostItemsFirst(WAREHOUSES, ORDER).orElseThrow();
        assertThat(greedy.parcels()).containsExactly(
                Map.entry("mumbai", Set.of("bag", "cap", "shoes", "socks")),
                Map.entry("delhi", Set.of("bottle")),
                Map.entry("chennai", Set.of("watch")));

        // Delhi and Chennai between them hold everything: two parcels.
        Plan best = WarehouseAllocator.fewestParcels(WAREHOUSES, ORDER).orElseThrow();
        assertThat(best.parcels()).containsExactly(
                Map.entry("delhi", Set.of("bottle", "shoes", "socks")),
                Map.entry("chennai", Set.of("bag", "cap", "watch")));
        assertThat(greedy.parcelCount()).isEqualTo(best.parcelCount() + 1);
    }
    // endregion usage

    @Test
    void handlesEmptyOrdersMissingItemsAndBadInput() {
        assertThat(WarehouseAllocator.mostItemsFirst(WAREHOUSES, Set.of()).orElseThrow().parcelCount()).isZero();
        assertThat(WarehouseAllocator.fewestParcels(WAREHOUSES, Set.of()).orElseThrow().parcelCount()).isZero();
        assertThat(WarehouseAllocator.fewestParcels(List.of(), Set.of()).orElseThrow().parcelCount()).isZero();
        assertThat(WarehouseAllocator.mostItemsFirst(WAREHOUSES, Set.of("shoes", "tent"))).isEmpty();
        assertThat(WarehouseAllocator.fewestParcels(WAREHOUSES, Set.of("shoes", "tent"))).isEmpty();
        assertThat(WarehouseAllocator.fewestParcels(WAREHOUSES, Set.of("watch")).orElseThrow().parcels())
                .containsExactly(Map.entry("chennai", Set.of("watch")));
        List<Warehouse> twins = List.of(new Warehouse("pune", Set.of("cap")), new Warehouse("pune", Set.of("bag")));
        assertThatIllegalArgumentException().isThrownBy(() -> WarehouseAllocator.mostItemsFirst(twins, Set.of("cap")));
        assertThatIllegalArgumentException().isThrownBy(() -> WarehouseAllocator.fewestParcels(twins, Set.of("cap")));
        assertThatIllegalArgumentException().isThrownBy(() -> WarehouseAllocator.fewestParcels(many(21, new Random(1)), Set.of("i0")));
    }

    private static List<Warehouse> many(int count, Random random) {
        List<Warehouse> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Set<String> skus = new HashSet<>();
            for (int k = random.nextInt(5); k >= 0; k--) {
                skus.add("i" + random.nextInt(10));
            }
            list.add(new Warehouse("w" + i, skus));
        }
        return list;
    }

    @Test
    void neverBeatsTheExactAnswerAndOftenLoses() {
        Random random = new Random(185);
        int greedyLost = 0;
        for (int round = 0; round < 400; round++) {
            List<Warehouse> warehouses = many(1 + random.nextInt(7), random);
            Set<String> order = new HashSet<>();
            for (int k = random.nextInt(8); k > 0; k--) {
                order.add("i" + random.nextInt(10));
            }
            var greedy = WarehouseAllocator.mostItemsFirst(warehouses, order);
            var best = WarehouseAllocator.fewestParcels(warehouses, order);
            assertThat(greedy.isPresent()).isEqualTo(best.isPresent());
            if (best.isPresent()) {
                assertSendsExactly(best.get(), warehouses, order);
                assertSendsExactly(greedy.orElseThrow(), warehouses, order);
                assertThat(greedy.get().parcelCount()).isGreaterThanOrEqualTo(best.get().parcelCount());
                if (greedy.get().parcelCount() > best.get().parcelCount()) {
                    greedyLost++;
                }
            }
        }
        assertThat(greedyLost).isPositive();
    }

    /** Every item once, from a warehouse that has it, and no empty parcels. */
    private static void assertSendsExactly(Plan plan, List<Warehouse> warehouses, Set<String> order) {
        List<String> sent = new ArrayList<>();
        plan.parcels().forEach((name, items) -> {
            Warehouse w = warehouses.stream().filter(x -> x.name().equals(name)).findFirst().orElseThrow();
            assertThat(w.skus()).containsAll(items);
            assertThat(items).isNotEmpty();
            sent.addAll(items);
        });
        assertThat(sent).containsExactlyInAnyOrderElementsOf(order);
    }

    @Test
    void triesEveryGroupOfTwentyWarehouses() {
        List<Warehouse> warehouses = new ArrayList<>();
        for (int i = 0; i < WarehouseAllocator.MAX_WAREHOUSES; i++) {
            warehouses.add(new Warehouse("w" + i, Set.of("i" + i, "i" + (i + 1) % 20)));
        }
        Set<String> order = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            order.add("i" + i);
        }
        assertThat(WarehouseAllocator.fewestParcels(warehouses, order).orElseThrow().parcelCount()).isEqualTo(10);
    }
}
