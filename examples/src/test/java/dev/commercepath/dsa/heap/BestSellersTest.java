package dev.commercepath.dsa.heap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.heap.BestSellers.OrderLine;
import dev.commercepath.dsa.heap.BestSellers.Seller;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BestSellersTest {

    // region usage
    @Test
    void ranksByUnitsThenSku() {
        List<OrderLine> lines = List.of(
            new OrderLine("KETTLE-01", 2),
            new OrderLine("MUG-RED", 5),
            new OrderLine("TEAPOT-3", 1),
            new OrderLine("KETTLE-01", 3),
            new OrderLine("MUG-BLUE", 5),
            new OrderLine("TEAPOT-3", 1));
        // KETTLE-01 5, MUG-BLUE 5, MUG-RED 5, TEAPOT-3 2: a three-way tie for first.
        assertThat(BestSellers.top(lines, 2)).containsExactly(
            new Seller("KETTLE-01", 5),
            new Seller("MUG-BLUE", 5));
    }
    // endregion usage

    @Test
    void handlesEdgeSizes() {
        List<OrderLine> one = List.of(new OrderLine("A", 1));
        assertThat(BestSellers.top(List.of(), 3)).isEmpty();
        assertThat(BestSellers.top(one, 0)).isEmpty();
        assertThat(BestSellers.top(one, 5)).containsExactly(new Seller("A", 1));
        assertThatThrownBy(() -> BestSellers.top(one, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrderLine("A", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void agreesWithAFullSortIncludingTies() {
        Random random = new Random(37);
        for (int round = 0; round < 500; round++) {
            List<OrderLine> lines = new ArrayList<>();
            int count = random.nextInt(60);
            for (int i = 0; i < count; i++) {
                lines.add(new OrderLine("SKU-" + random.nextInt(15), 1 + random.nextInt(3)));   // lots of ties
            }
            int k = random.nextInt(18);
            assertThat(BestSellers.top(lines, k)).isEqualTo(bySorting(lines, k));
        }
    }

    @Test
    void handlesAMillionLinesOverFiftyThousandSkus() {
        Random random = new Random(41);
        List<OrderLine> lines = new ArrayList<>(1_000_000);
        for (int i = 0; i < 1_000_000; i++) {
            lines.add(new OrderLine("SKU-" + random.nextInt(50_000), 1 + random.nextInt(4)));
        }
        assertThat(BestSellers.top(lines, 10)).isEqualTo(bySorting(lines, 10));
    }

    private static List<Seller> bySorting(List<OrderLine> lines, int k) {
        Map<String, Long> units = new HashMap<>();
        lines.forEach(l -> units.merge(l.sku(), (long) l.quantity(), Long::sum));
        List<Seller> all = new ArrayList<>();
        units.forEach((sku, u) -> all.add(new Seller(sku, u)));
        all.sort(BestSellers.RANKING);
        return all.subList(0, Math.min(k, all.size()));
    }
}
