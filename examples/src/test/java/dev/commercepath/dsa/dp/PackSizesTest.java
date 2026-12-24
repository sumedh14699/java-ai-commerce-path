package dev.commercepath.dsa.dp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.dp.PackSizes.Shipment;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PackSizesTest {

    // region usage
    private static final int[] BOXES = {6, 10, 25};

    @Test
    void sendsExactlyTheUnitsOrderedInTheFewestPacks() {
        // Biggest first takes a 25, leaves 12, takes a 10, and is stuck with 2.
        assertThat(PackSizes.biggestFirst(BOXES, 37)).isEmpty();
        assertThat(PackSizes.fewestPacks(BOXES, 37)).contains(new Shipment(Map.of(6, 2, 25, 1), 3));

        // Here biggest first finds an answer, but not the best one.
        assertThat(PackSizes.biggestFirst(new int[] {1, 6, 10}, 12)).contains(new Shipment(Map.of(1, 2, 10, 1), 3));
        assertThat(PackSizes.fewestPacks(new int[] {1, 6, 10}, 12)).contains(new Shipment(Map.of(6, 2), 2));

        assertThat(PackSizes.fewestPacks(BOXES, 7)).isEmpty();      // no mix makes exactly 7
    }
    // endregion usage

    @Test
    void handlesZeroOneSizeRepeatsAndBadInput() {
        assertThat(PackSizes.fewestPacks(BOXES, 0)).contains(new Shipment(Map.of(), 0));
        assertThat(PackSizes.fewestPacks(new int[] {4}, 12)).contains(new Shipment(Map.of(4, 3), 3));
        assertThat(PackSizes.fewestPacks(new int[] {5, 5, 2}, 9)).contains(new Shipment(Map.of(2, 2, 5, 1), 3));
        assertThatIllegalArgumentException().isThrownBy(() -> PackSizes.fewestPacks(new int[] {}, 3));
        assertThatIllegalArgumentException().isThrownBy(() -> PackSizes.fewestPacks(new int[] {0, 3}, 3));
        assertThatIllegalArgumentException().isThrownBy(() -> PackSizes.fewestPacks(BOXES, -1));
        assertThatIllegalArgumentException().isThrownBy(() -> PackSizes.fewestPacks(BOXES, PackSizes.MAX_UNITS + 1));
    }

    @Test
    void agreesWithTheFewestCoinsAndAddsUp() {
        Random random = new Random(167);
        for (int round = 0; round < 400; round++) {
            int[] sizes = random.ints(1 + random.nextInt(4), 1, 15).toArray();
            int units = random.nextInt(60);
            Optional<Shipment> best = PackSizes.fewestPacks(sizes, units);
            int coins = LinearDp.fewestCoins(sizes, units);
            assertThat(best.map(Shipment::packCount).orElse(-1)).isEqualTo(coins);
            best.ifPresent(s -> {
                assertThat(s.packs().entrySet().stream().mapToInt(e -> e.getKey() * e.getValue()).sum()).isEqualTo(units);
                assertThat(s.packs().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(s.packCount());
            });
            PackSizes.biggestFirst(sizes, units).ifPresent(g -> assertThat(g.packCount()).isGreaterThanOrEqualTo(coins));
        }
    }

    @Test
    void packsAMillionUnits() {
        Shipment s = PackSizes.fewestPacks(BOXES, PackSizes.MAX_UNITS).orElseThrow();
        assertThat(s.packCount()).isEqualTo(40_000);            // 25 goes into a million exactly
    }
}
