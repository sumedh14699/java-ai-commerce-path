package dev.commercepath.dsa.advancedgraphs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Shortest paths when edges have costs (weights) that are zero or more. Dijkstra's algorithm
 * settles nodes in order of distance, using a priority queue.
 */
public final class ShortestPaths {

    /** The distance of a node that cannot be reached. */
    public static final long UNREACHABLE = Long.MAX_VALUE;

    private ShortestPaths() {
    }

    // region model
    public record Edge(int to, long weight) {
        public Edge {
            if (weight < 0) {
                throw new IllegalArgumentException("Dijkstra needs weights of 0 or more: " + weight);
            }
        }
    }

    /** Each {a, b, w} is a two-way edge of weight w between a and b. */
    public static List<List<Edge>> undirected(int n, long[][] edges) {
        List<List<Edge>> adj = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            adj.add(new ArrayList<>());
        }
        for (long[] e : edges) {
            if (e.length != 3 || e[0] < 0 || e[0] >= n || e[1] < 0 || e[1] >= n) {
                throw new IllegalArgumentException("An edge is {a, b, weight} with a and b from 0 to " + (n - 1));
            }
            adj.get((int) e[0]).add(new Edge((int) e[1], e[2]));
            adj.get((int) e[1]).add(new Edge((int) e[0], e[2]));
        }
        return adj;
    }
    // endregion model

    // region brute-force
    /** Relax every edge, n - 1 times over: slow, O(V · E), but simple. This is Bellman-Ford. */
    public static long[] byRelaxingEveryEdge(List<List<Edge>> adj, int source) {
        int n = adj.size();
        long[] dist = new long[n];
        Arrays.fill(dist, UNREACHABLE);
        dist[source] = 0;
        // A shortest path has at most n - 1 edges, and each round fixes at least one more of them.
        for (int round = 1; round < n; round++) {
            for (int u = 0; u < n; u++) {
                if (dist[u] == UNREACHABLE) {
                    continue;
                }
                for (Edge e : adj.get(u)) {
                    dist[e.to()] = Math.min(dist[e.to()], dist[u] + e.weight());
                }
            }
        }
        return dist;
    }
    // endregion brute-force

    // region dijkstra
    /** dist[v] is the cost of the cheapest path from the source; prev[v] is the node before v on it. */
    public record Result(long[] dist, int[] prev) {
    }

    public static Result dijkstra(List<List<Edge>> adj, int source) {
        int n = adj.size();
        long[] dist = new long[n];
        int[] prev = new int[n];
        Arrays.fill(dist, UNREACHABLE);
        Arrays.fill(prev, -1);
        // Entries are {distance, node}. A node can be in the queue more than once; only the
        // smallest entry counts, and the others are skipped when they come out.
        PriorityQueue<long[]> queue = new PriorityQueue<>(Comparator.comparingLong(entry -> entry[0]));
        dist[source] = 0;
        queue.add(new long[] {0, source});
        while (!queue.isEmpty()) {
            long[] top = queue.poll();
            int u = (int) top[1];
            if (top[0] > dist[u]) {
                continue;                               // stale: u was settled more cheaply already
            }
            for (Edge e : adj.get(u)) {                 // u is settled: dist[u] is final
                long d = Math.addExact(dist[u], e.weight());
                if (d < dist[e.to()]) {                 // relax: a cheaper way to e.to()
                    dist[e.to()] = d;
                    prev[e.to()] = u;
                    queue.add(new long[] {d, e.to()});
                }
            }
        }
        return new Result(dist, prev);
    }
    // endregion dijkstra

    // region path
    /** The nodes from the source to target, or an empty list if target cannot be reached. */
    public static List<Integer> path(Result result, int target) {
        if (result.dist()[target] == UNREACHABLE) {
            return List.of();
        }
        List<Integer> path = new ArrayList<>();
        for (int v = target; v != -1; v = result.prev()[v]) {
            path.add(v);
        }
        return path.reversed();
    }
    // endregion path
}
