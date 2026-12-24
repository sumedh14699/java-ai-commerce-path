package dev.commercepath.dsa.advancedgraphs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.advancedgraphs.DeliveryRouter.Road;
import dev.commercepath.dsa.advancedgraphs.DeliveryRouter.Route;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeliveryRouterTest {

    // region usage
    @Test
    void sendsEachPlaceToTheWarehouseThatReachesItFirst() {
        List<Road> roads = List.of(
            new Road("north-wh", "market", 7),
            new Road("north-wh", "station", 4),
            new Road("station", "market", 2),
            new Road("market", "park", 6),
            new Road("station", "lake", 9),
            new Road("south-wh", "lake", 3),
            new Road("south-wh", "park", 5),
            new Road("park", "lake", 4),
            new Road("north-wh", "junction", 8),
            new Road("south-wh", "junction", 8),
            new Road("fort", "mill", 2));                       // no warehouse can reach these two
        Map<String, Route> plan = DeliveryRouter.nearestWarehouse(roads, Set.of("north-wh", "south-wh"));

        assertThat(plan.get("market")).isEqualTo(new Route("north-wh", 6, List.of("north-wh", "station", "market")));
        assertThat(plan.get("park")).isEqualTo(new Route("south-wh", 5, List.of("south-wh", "park")));
        assertThat(plan.get("lake")).isEqualTo(new Route("south-wh", 3, List.of("south-wh", "lake")));
        assertThat(plan.get("junction").warehouse()).isEqualTo("north-wh");   // a tie: the first name wins
        assertThat(plan).doesNotContainKeys("fort", "mill");
    }
    // endregion usage

    @Test
    void handlesNoRoadsNoWarehousesAndBadRoads() {
        assertThat(DeliveryRouter.nearestWarehouse(List.of(), Set.of("wh")))
            .containsExactlyEntriesOf(Map.of("wh", new Route("wh", 0, List.of("wh"))));
        assertThat(DeliveryRouter.nearestWarehouse(List.of(new Road("a", "b", 1)), Set.of())).isEmpty();
        assertThat(DeliveryRouter.nearestWarehouse(List.of(new Road("wh", "a", 0), new Road("a", "a", 3)), Set.of("wh")).get("a"))
            .isEqualTo(new Route("wh", 0, List.of("wh", "a")));
        assertThatIllegalArgumentException().isThrownBy(() -> new Road("a", "b", -1));
    }

    @Test
    void agreesWithOneSearchPerWarehouse() {
        Random random = new Random(137);
        for (int round = 0; round < 300; round++) {
            int n = 2 + random.nextInt(8);
            List<Road> roads = new ArrayList<>();
            long[][] edges = new long[random.nextInt(14)][];
            for (int i = 0; i < edges.length; i++) {
                int a = random.nextInt(n);
                int b = random.nextInt(n);
                int m = random.nextInt(10);
                roads.add(new Road("p" + a, "p" + b, m));
                edges[i] = new long[] {a, b, m};
            }
            Set<String> warehouses = Set.of("p0", "p" + (1 + random.nextInt(n - 1)));
            Map<String, Route> plan = DeliveryRouter.nearestWarehouse(roads, warehouses);
            var g = ShortestPaths.undirected(n, edges);
            for (int p = 0; p < n; p++) {
                // The reference: the smallest (minutes, warehouse name) over a separate search from each warehouse.
                String bestWarehouse = null;
                long best = ShortestPaths.UNREACHABLE;
                for (String w : new java.util.TreeSet<>(warehouses)) {
                    long d = ShortestPaths.dijkstra(g, Integer.parseInt(w.substring(1))).dist()[p];
                    if (d < best) {
                        best = d;
                        bestWarehouse = w;
                    }
                }
                Route route = plan.get("p" + p);
                if (bestWarehouse == null) {
                    assertThat(route).isNull();
                    continue;
                }
                assertThat(route.warehouse()).isEqualTo(bestWarehouse);
                assertThat(route.minutes()).isEqualTo(best);
                assertThat(route.stops().get(0)).isEqualTo(bestWarehouse);
                assertThat(route.stops().get(route.stops().size() - 1)).isEqualTo("p" + p);
                long drive = 0;
                for (int i = 0; i + 1 < route.stops().size(); i++) {
                    String a = route.stops().get(i);
                    String b = route.stops().get(i + 1);
                    drive += roads.stream().filter(r -> r.from().equals(a) && r.to().equals(b) || r.from().equals(b) && r.to().equals(a))
                        .mapToInt(Road::minutes).min().orElseThrow();
                }
                assertThat(drive).isEqualTo(best);                // the route really takes that long
            }
        }
    }

    @Test
    void plansACityOfTenThousandPlaces() {
        int size = 100;
        List<Road> roads = new ArrayList<>();
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (c + 1 < size) {
                    roads.add(new Road(r + "," + c, r + "," + (c + 1), 1));
                }
                if (r + 1 < size) {
                    roads.add(new Road(r + "," + c, (r + 1) + "," + c, 1));
                }
            }
        }
        Map<String, Route> plan = DeliveryRouter.nearestWarehouse(roads, Set.of("0,0", "99,99"));
        assertThat(plan).hasSize(size * size);
        assertThat(plan.get("0,99")).extracting(Route::warehouse, Route::minutes).containsExactly("0,0", 99L);   // a tie
        assertThat(plan.get("98,99")).extracting(Route::warehouse, Route::minutes).containsExactly("99,99", 1L);
    }
}
