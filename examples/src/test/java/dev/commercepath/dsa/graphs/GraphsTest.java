package dev.commercepath.dsa.graphs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The same graphs are checked against the visualizer in tests/unit/algorithms/graphs.test.ts. */
class GraphsTest {

    // A-B, A-C, B-D, C-D, D-E, and F on its own: the visualizer's first preset.
    private static final List<List<Integer>> SMALL = Graphs.undirected(6, new int[][] {{0, 1}, {0, 2}, {1, 3}, {2, 3}, {3, 4}});

    @Test
    void findsFewestEdgesFromOneOrMoreSources() {
        assertThat(Graphs.distances(SMALL, 0)).containsExactly(0, 1, 1, 2, 3, -1);
        assertThat(Graphs.distances(SMALL, 0, 4)).containsExactly(0, 1, 1, 1, 0, -1);
        assertThat(Graphs.distances(SMALL, 0, 0)).containsExactly(0, 1, 1, 2, 3, -1);   // a repeated source
    }

    @Test
    void numbersComponentsInOrderOfTheirFirstNode() {
        // A-B, B-C, A-C, D-E, and F on its own.
        List<List<Integer>> g = Graphs.undirected(6, new int[][] {{0, 1}, {1, 2}, {0, 2}, {3, 4}});
        assertThat(Graphs.components(g)).containsExactly(0, 0, 0, 1, 1, 2);
        assertThat(Graphs.components(Graphs.undirected(4, new int[][] {{0, 1}, {0, 2}, {0, 3}, {1, 2}, {2, 3}, {3, 1}})))
            .containsOnly(0);                                   // every node pushed more than once
    }

    @Test
    void ordersDependenciesWithKahn() {
        // cfg>db, cfg>auth, auth>cart, db>cart, db>cat, cat>web, cart>web, with nodes numbered
        // in the order they first appear: cfg 0, db 1, auth 2, cart 3, cat 4, web 5.
        List<List<Integer>> g = Graphs.directed(6, new int[][] {{0, 1}, {0, 2}, {2, 3}, {1, 3}, {1, 4}, {4, 5}, {3, 5}});
        assertThat(Graphs.topologicalOrder(g)).contains(List.of(0, 1, 2, 4, 3, 5));
        // cfg>db, db>cart, cart>db, cart>web: db and cart wait for each other.
        assertThat(Graphs.topologicalOrder(Graphs.directed(4, new int[][] {{0, 1}, {1, 2}, {2, 1}, {2, 3}}))).isEmpty();
    }

    @Test
    void handlesEmptyOneNodeSelfLoopsAndRepeatedEdges() {
        List<List<Integer>> none = Graphs.undirected(0, new int[][] {});
        assertThat(Graphs.distances(none)).isEmpty();
        assertThat(Graphs.components(none)).isEmpty();
        assertThat(Graphs.topologicalOrder(none)).contains(List.of());
        List<List<Integer>> one = Graphs.undirected(1, new int[][] {});
        assertThat(Graphs.distances(one, 0)).containsExactly(0);
        assertThat(Graphs.components(one)).containsExactly(0);
        List<List<Integer>> loopy = Graphs.undirected(2, new int[][] {{0, 0}, {0, 1}, {1, 0}});
        assertThat(Graphs.distances(loopy, 0)).containsExactly(0, 1);
        assertThat(Graphs.components(loopy)).containsExactly(0, 0);
        assertThat(Graphs.topologicalOrder(Graphs.directed(2, new int[][] {{0, 1}, {0, 1}}))).contains(List.of(0, 1));
        assertThat(Graphs.topologicalOrder(Graphs.directed(1, new int[][] {{0, 0}}))).isEmpty();   // needs itself
        assertThatIllegalArgumentException().isThrownBy(() -> Graphs.undirected(2, new int[][] {{0, 2}}));
        assertThatIllegalArgumentException().isThrownBy(() -> Graphs.directed(-1, new int[][] {}));
    }

    @Test
    void breadthFirstAgreesWithTryingEveryPath() {
        Random random = new Random(71);
        for (int round = 0; round < 400; round++) {
            int n = 1 + random.nextInt(7);
            List<List<Integer>> g = Graphs.undirected(n, randomEdges(random, n, random.nextInt(11)));
            int start = random.nextInt(n);
            int[] dist = Graphs.distances(g, start);
            for (int target = 0; target < n; target++) {
                assertThat(dist[target]).isEqualTo(Graphs.shortestByEveryPath(g, start, target));
            }
            // With two sources, each node is as far as the nearer one.
            int other = random.nextInt(n);
            int[] fromOther = Graphs.distances(g, other);
            int[] both = Graphs.distances(g, start, other);
            for (int v = 0; v < n; v++) {
                assertThat(both[v]).isEqualTo(nearer(dist[v], fromOther[v]));
            }
        }
    }

    @Test
    void componentsAgreeWithReachability() {
        Random random = new Random(73);
        for (int round = 0; round < 300; round++) {
            int n = 1 + random.nextInt(9);
            List<List<Integer>> g = Graphs.undirected(n, randomEdges(random, n, random.nextInt(9)));
            int[] comp = Graphs.components(g);
            for (int u = 0; u < n; u++) {
                int[] dist = Graphs.distances(g, u);
                for (int v = 0; v < n; v++) {
                    assertThat(comp[u] == comp[v]).isEqualTo(dist[v] >= 0);
                }
            }
        }
    }

    @Test
    void topologicalOrderAgreesWithACycleCheck() {
        Random random = new Random(79);
        int orders = 0;
        for (int round = 0; round < 500; round++) {
            int n = 1 + random.nextInt(8);
            List<List<Integer>> g = Graphs.directed(n, randomEdges(random, n, random.nextInt(10)));
            Optional<List<Integer>> order = Graphs.topologicalOrder(g);
            assertThat(order.isPresent()).isEqualTo(!hasCycle(g));
            if (order.isPresent()) {
                orders++;
                List<Integer> o = order.get();
                assertThat(o).containsExactlyInAnyOrderElementsOf(IntStream.range(0, n).boxed().toList());
                for (int a = 0; a < n; a++) {
                    for (int b : g.get(a)) {
                        assertThat(o.indexOf(a)).as("edge %d -> %d", a, b).isLessThan(o.indexOf(b));
                    }
                }
            }
        }
        assertThat(orders).isBetween(100, 450);                 // both outcomes were tested
    }

    @Test
    void handlesAChainOfAHundredThousandNodes() {
        int n = 100_000;
        int[][] edges = new int[n - 1][];
        for (int i = 0; i < n - 1; i++) {
            edges[i] = new int[] {n - 2 - i, n - 1 - i};        // listed from the far end
        }
        assertThat(Graphs.distances(Graphs.undirected(n, edges), 0)[n - 1]).isEqualTo(n - 1);
        assertThat(Graphs.components(Graphs.undirected(n, edges))).containsOnly(0);   // a stack, so no overflow
        assertThat(Graphs.topologicalOrder(Graphs.directed(n, edges))).contains(IntStream.range(0, n).boxed().toList());
    }

    private static int[][] randomEdges(Random random, int n, int count) {
        int[][] edges = new int[count][];
        for (int i = 0; i < count; i++) {
            edges[i] = new int[] {random.nextInt(n), random.nextInt(n)};
        }
        return edges;
    }

    private static int nearer(int a, int b) {
        if (a < 0) {
            return b;
        }
        return b < 0 ? a : Math.min(a, b);
    }

    /** A different method on purpose: depth-first search, looking for an edge back into the current path. */
    private static boolean hasCycle(List<List<Integer>> g) {
        int[] state = new int[g.size()];                        // 0 new, 1 on the current path, 2 finished
        for (int v = 0; v < g.size(); v++) {
            if (state[v] == 0 && reachesPath(g, v, state)) {
                return true;
            }
        }
        return false;
    }

    private static boolean reachesPath(List<List<Integer>> g, int v, int[] state) {
        state[v] = 1;
        for (int w : new ArrayList<>(g.get(v))) {
            if (state[w] == 1 || state[w] == 0 && reachesPath(g, w, state)) {
                return true;
            }
        }
        state[v] = 2;
        return false;
    }
}
