package dev.commercepath.dsa.graphs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.graphs.ServiceStartOrder.Cycle;
import dev.commercepath.dsa.graphs.ServiceStartOrder.Plan;
import dev.commercepath.dsa.graphs.ServiceStartOrder.Waves;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ServiceStartOrderTest {

    // region usage
    @Test
    void startsServicesInWaves() {
        Map<String, List<String>> needs = Map.of(
            "config", List.of(),
            "db", List.of("config"),
            "cache", List.of("config"),
            "catalog", List.of("db", "cache"),
            "pricing", List.of("db"),
            "cart", List.of("catalog", "pricing", "cache"),
            "checkout", List.of("cart", "pricing"),
            "gateway", List.of("catalog", "cart", "checkout"));
        assertThat(ServiceStartOrder.plan(needs)).isEqualTo(new Waves(List.of(
            List.of("config"),
            List.of("cache", "db"),                 // these two can start at the same time
            List.of("catalog", "pricing"),
            List.of("cart"),
            List.of("checkout"),
            List.of("gateway"))));
    }

    @Test
    void namesTheLoopWhenNoOrderExists() {
        Map<String, List<String>> needs = Map.of(
            "checkout", List.of("orders"),
            "orders", List.of("payments"),
            "payments", List.of("orders"));         // orders and payments wait for each other
        assertThat(ServiceStartOrder.plan(needs)).isEqualTo(new Cycle(List.of("orders", "payments", "orders")));
    }
    // endregion usage

    @Test
    void handlesEmptyOneServiceRepeatsAndBadNames() {
        assertThat(ServiceStartOrder.plan(Map.of())).isEqualTo(new Waves(List.of()));
        assertThat(ServiceStartOrder.plan(Map.of("api", List.of()))).isEqualTo(new Waves(List.of(List.of("api"))));
        assertThat(ServiceStartOrder.plan(Map.of("api", List.of("db", "db"), "db", List.of())))
            .isEqualTo(new Waves(List.of(List.of("db"), List.of("api"))));   // a need listed twice counts once
        assertThat(ServiceStartOrder.plan(Map.of("api", List.of("api")))).isEqualTo(new Cycle(List.of("api", "api")));
        assertThatIllegalArgumentException().isThrownBy(() -> ServiceStartOrder.plan(Map.of("api", List.of("db"))))
            .withMessageContaining("api needs db");
    }

    @Test
    void startsTenThousandServicesInAChain() {
        Map<String, List<String>> needs = new HashMap<>();
        for (int i = 0; i < 10_000; i++) {
            needs.put(name(i), i == 0 ? List.of() : List.of(name(i - 1)));
        }
        Plan plan = ServiceStartOrder.plan(needs);
        assertThat(plan).isInstanceOf(Waves.class);
        List<List<String>> waves = ((Waves) plan).waves();
        assertThat(waves).hasSize(10_000);
        assertThat(waves.get(9_999)).containsExactly(name(9_999));
    }

    @Test
    void agreesWithWorkingOutEachWaveDirectly() {
        Random random = new Random(89);
        int cycles = 0;
        for (int round = 0; round < 400; round++) {
            int n = 1 + random.nextInt(10);
            Map<String, List<String>> needs = new HashMap<>();
            for (int i = 0; i < n; i++) {
                List<String> own = new ArrayList<>();
                int count = random.nextInt(3);
                for (int k = 0; k < count; k++) {
                    // Mostly needs on earlier services; sometimes on any, which may close a loop.
                    int dep = random.nextInt(8) == 0 ? random.nextInt(n) : (i == 0 ? -1 : random.nextInt(i));
                    if (dep >= 0) {
                        own.add(name(dep));
                    }
                }
                needs.put(name(i), own);
            }
            Plan plan = ServiceStartOrder.plan(needs);
            Map<String, Integer> level = new HashMap<>();
            boolean loop = false;
            for (String s : needs.keySet()) {
                loop |= waveOf(s, needs, level, new HashSet<>()) < 0;
            }
            if (loop) {
                cycles++;
                assertThat(plan).isInstanceOf(Cycle.class);
                List<String> path = ((Cycle) plan).path();
                assertThat(path.get(0)).isEqualTo(path.get(path.size() - 1));
                assertThat(new HashSet<>(path.subList(0, path.size() - 1))).hasSize(path.size() - 1);
                for (int i = 0; i + 1 < path.size(); i++) {
                    assertThat(needs.get(path.get(i))).contains(path.get(i + 1));
                }
            } else {
                assertThat(plan).isInstanceOf(Waves.class);
                List<List<String>> waves = ((Waves) plan).waves();
                for (int w = 0; w < waves.size(); w++) {
                    assertThat(waves.get(w)).isSorted();
                    for (String s : waves.get(w)) {
                        assertThat(level.get(s)).as(s).isEqualTo(w);
                    }
                }
                assertThat(waves.stream().mapToInt(List::size).sum()).isEqualTo(n);
            }
        }
        assertThat(cycles).isBetween(20, 380);                  // both outcomes were tested
    }

    private static String name(int i) {
        return "s%05d".formatted(i);
    }

    /** 0 if a service needs nothing, else one more than its latest need; -1 if it sits on or behind a loop. */
    private static int waveOf(String s, Map<String, List<String>> needs, Map<String, Integer> level, Set<String> path) {
        if (level.containsKey(s)) {
            return level.get(s);
        }
        if (!path.add(s)) {
            return -1;
        }
        int wave = 0;
        for (String dep : needs.get(s)) {
            int w = waveOf(dep, needs, level, path);
            if (w < 0) {
                return -1;
            }
            wave = Math.max(wave, w + 1);
        }
        path.remove(s);
        level.put(s, wave);
        return wave;
    }
}
