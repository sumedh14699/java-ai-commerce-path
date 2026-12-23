package dev.commercepath.dsa.binarysearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.binarysearch.PriceTiers.Tier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The same tiers are used by the visualizer test in tests/unit/algorithms/binary-search.test.ts. */
class PriceTiersTest {

    // region usage
    private final PriceTiers tiers = new PriceTiers(List.of(
            new Tier(1, 25_000),     // 1 to 9: ₹250 each
            new Tier(10, 22_000),    // 10 to 49: ₹220
            new Tier(50, 20_000),    // 50 to 99: ₹200
            new Tier(100, 18_000))); // 100 or more: ₹180

    @Test
    void picksTheTierForEachQuantity() {
        assertThat(tiers.unitPriceFor(1)).isEqualTo(25_000);
        assertThat(tiers.unitPriceFor(9)).isEqualTo(25_000);
        assertThat(tiers.unitPriceFor(10)).isEqualTo(22_000);   // a boundary belongs to the new tier
        assertThat(tiers.unitPriceFor(49)).isEqualTo(22_000);
        assertThat(tiers.unitPriceFor(50)).isEqualTo(20_000);
        assertThat(tiers.unitPriceFor(1_000_000)).isEqualTo(18_000);
        assertThat(tiers.lineTotalPaise(12)).isEqualTo(264_000);  // 12 × ₹220 = ₹2,640
    }
    // endregion usage

    @Test
    void worksWithOneTier() {
        PriceTiers flat = new PriceTiers(List.of(new Tier(1, 9_900)));
        assertThat(flat.unitPriceFor(1)).isEqualTo(9_900);
        assertThat(flat.unitPriceFor(Integer.MAX_VALUE)).isEqualTo(9_900);
    }

    @Test
    void agreesWithALinearScanOnManyTiers() {
        List<Tier> many = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) {
            many.add(new Tier(1 + i * 7, 100_000 - i));
        }
        PriceTiers big = new PriceTiers(many);
        for (int quantity = 1; quantity < 7_100; quantity++) {
            long expected = 0;
            for (Tier tier : many) {
                if (tier.minQuantity() <= quantity) {
                    expected = tier.unitPricePaise();
                }
            }
            assertThat(big.unitPriceFor(quantity)).isEqualTo(expected);
        }
    }

    @Test
    void rejectsBadTiersAndQuantities() {
        assertThatThrownBy(() -> new PriceTiers(List.of())).hasMessageContaining("start at quantity 1");
        assertThatThrownBy(() -> new PriceTiers(List.of(new Tier(5, 100)))).hasMessageContaining("start at quantity 1");
        assertThatThrownBy(() -> new PriceTiers(List.of(new Tier(1, 100), new Tier(10, 90), new Tier(10, 80))))
                .hasMessageContaining("strictly increasing");
        assertThatThrownBy(() -> new Tier(0, 100)).hasMessageContaining("at least 1");
        assertThatThrownBy(() -> tiers.unitPriceFor(0)).hasMessageContaining("at least 1");
    }
}
