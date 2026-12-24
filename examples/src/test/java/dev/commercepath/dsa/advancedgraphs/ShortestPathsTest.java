package dev.commercepath.dsa.advancedgraphs;

import static dev.commercepath.dsa.advancedgraphs.ShortestPaths.UNREACHABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.advancedgraphs.ShortestPaths.Edge;
import dev.commercepath.dsa.advancedgraphs.ShortestPaths.Result;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same graph is checked against the visualizer in tests/unit/algorithms/graphs-advanced.test.ts. */
class ShortestPathsTest {

    // A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, and F on its own: the visualizer's first preset.
    private static final List<List<Edge>> ROADS = ShortestPaths.undirected(6,
        new long[][] {{0, 1, 4}, {0, 2, 1}, {2, 1, 2}, {1, 3, 5}, {2, 3, 8}, {3, 4, 3}});

    @Test
    void findsCheapestPathsAndTheirRoutes() {
        Result r = ShortestPaths.dijkstra(ROADS, 0);
        assertThat(r.dist()).containsExactly(0, 3, 1, 8, 11, UNREACHABLE);
        assertThat(ShortestPaths.path(r, 4)).containsExactly(0, 2, 1, 3, 4);   // A C B D E: 1 + 2 + 5 + 3
        assertThat(ShortestPaths.path(r, 0)).containsExactly(0);
        assertThat(ShortestPaths.path(r, 5)).isEmpty();
    }

    @Test
    void handlesOneNodeZeroWeightsRepeatedEdgesAndBadInput() {
        assertThat(ShortestPaths.dijkstra(ShortestPaths.undirected(1, new long[][] {}), 0).dist()).containsExactly(0);
        List<List<Edge>> g = ShortestPaths.undirected(3, new long[][] {{0, 1, 5}, {0, 1, 2}, {1, 2, 0}, {2, 2, 7}});
        assertThat(ShortestPaths.dijkstra(g, 0).dist()).containsExactly(0, 2, 2);
        assertThatIllegalArgumentException().isThrownBy(() -> new Edge(1, -1));
        assertThatIllegalArgumentException().isThrownBy(() -> ShortestPaths.undirected(2, new long[][] {{0, 2, 1}}));
    }

    @Test
    void agreesWithRelaxingEveryEdge() {
        Random random = new Random(109);
        for (int round = 0; round < 500; round++) {
            int n = 1 + random.nextInt(8);
            long[][] edges = new long[random.nextInt(14)][];
            for (int i = 0; i < edges.length; i++) {
                edges[i] = new long[] {random.nextInt(n), random.nextInt(n), random.nextInt(21)};
            }
            List<List<Edge>> g = ShortestPaths.undirected(n, edges);
            int source = random.nextInt(n);
            Result r = ShortestPaths.dijkstra(g, source);
            assertThat(r.dist()).containsExactly(ShortestPaths.byRelaxingEveryEdge(g, source));
            for (int t = 0; t < n; t++) {
                assertThat(cost(g, ShortestPaths.path(r, t))).isEqualTo(r.dist()[t]);   // the route really costs that
            }
        }
    }

    @Test
    void handlesAChainOfAHundredThousandNodesAndADenseGraph() {
        int n = 100_000;
        long[][] chain = new long[n - 1][];
        for (int i = 0; i < n - 1; i++) {
            chain[i] = new long[] {i, i + 1, 1};
        }
        assertThat(ShortestPaths.dijkstra(ShortestPaths.undirected(n, chain), 0).dist()[n - 1]).isEqualTo(n - 1);
        Random random = new Random(113);
        int m = 200;
        long[][] all = new long[m * (m - 1) / 2][];
        int k = 0;
        for (int a = 0; a < m; a++) {
            for (int b = a + 1; b < m; b++) {
                all[k++] = new long[] {a, b, 1 + random.nextInt(1_000)};
            }
        }
        List<List<Edge>> dense = ShortestPaths.undirected(m, all);
        assertThat(ShortestPaths.dijkstra(dense, 0).dist()).containsExactly(ShortestPaths.byRelaxingEveryEdge(dense, 0));
    }

    /** The cost of walking a path, taking the cheapest edge between each pair; UNREACHABLE for no path. */
    private static long cost(List<List<Edge>> g, List<Integer> path) {
        if (path.isEmpty()) {
            return UNREACHABLE;
        }
        long total = 0;
        for (int i = 0; i + 1 < path.size(); i++) {
            int b = path.get(i + 1);
            total += g.get(path.get(i)).stream().filter(e -> e.to() == b).mapToLong(Edge::weight).min().orElseThrow();
        }
        return total;
    }
}
