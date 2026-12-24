package dev.commercepath.dsa.graphs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Graph templates on nodes numbered 0 to n - 1, stored as adjacency lists: for each node, the
 * nodes its edges lead to. Breadth-first search for fewest edges, depth-first search for
 * components, and Kahn's algorithm for a topological order.
 */
public final class Graphs {

    private Graphs() {
    }

    // region build
    /** Each edge {a, b} joins a and b both ways. A node with no edges still gets an empty list. */
    public static List<List<Integer>> undirected(int n, int[][] edges) {
        List<List<Integer>> adj = empty(n);
        for (int[] e : edges) {
            check(n, e);
            adj.get(e[0]).add(e[1]);
            adj.get(e[1]).add(e[0]);
        }
        return adj;
    }

    /** Each edge {a, b} points from a to b: a must come before b. */
    public static List<List<Integer>> directed(int n, int[][] edges) {
        List<List<Integer>> adj = empty(n);
        for (int[] e : edges) {
            check(n, e);
            adj.get(e[0]).add(e[1]);
        }
        return adj;
    }
    // endregion build

    private static List<List<Integer>> empty(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("n must not be negative: " + n);
        }
        List<List<Integer>> adj = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            adj.add(new ArrayList<>());
        }
        return adj;
    }

    private static void check(int n, int[] edge) {
        if (edge.length != 2 || edge[0] < 0 || edge[0] >= n || edge[1] < 0 || edge[1] >= n) {
            throw new IllegalArgumentException("An edge needs two nodes from 0 to " + (n - 1) + ": " + Arrays.toString(edge));
        }
    }

    // region brute-force
    /** Fewest edges from start to target by trying every path that does not repeat a node. -1 if none. */
    public static int shortestByEveryPath(List<List<Integer>> adj, int start, int target) {
        return walk(adj, start, target, new boolean[adj.size()]);
    }

    private static int walk(List<List<Integer>> adj, int at, int target, boolean[] onPath) {
        if (at == target) {
            return 0;
        }
        onPath[at] = true;                              // choose
        int best = -1;
        for (int next : adj.get(at)) {
            if (!onPath[next]) {
                int rest = walk(adj, next, target, onPath);   // explore
                if (rest >= 0 && (best < 0 || rest + 1 < best)) {
                    best = rest + 1;
                }
            }
        }
        onPath[at] = false;                             // undo, as in backtracking
        return best;
    }
    // endregion brute-force

    // region bfs
    /** Fewest edges from the nearest source to every node; -1 where no source reaches. */
    public static int[] distances(List<List<Integer>> adj, int... sources) {
        int[] dist = new int[adj.size()];
        Arrays.fill(dist, -1);                          // -1 also means "not seen yet"
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int s : sources) {
            if (dist[s] < 0) {
                dist[s] = 0;
                queue.add(s);
            }
        }
        while (!queue.isEmpty()) {
            int u = queue.poll();
            for (int v : adj.get(u)) {
                if (dist[v] < 0) {                      // mark when queued, not when taken out
                    dist[v] = dist[u] + 1;
                    queue.add(v);
                }
            }
        }
        return dist;
    }
    // endregion bfs

    // region components
    /**
     * A component number for each node, from 0: nodes joined by any path share a number. Depth-first:
     * a node is marked when it is popped, so the search follows the newest neighbour as deep as it goes.
     */
    public static int[] components(List<List<Integer>> adj) {
        int[] comp = new int[adj.size()];
        Arrays.fill(comp, -1);
        ArrayDeque<Integer> stack = new ArrayDeque<>(); // a stack, not recursion: no depth limit
        int count = 0;
        for (int start = 0; start < adj.size(); start++) {
            if (comp[start] >= 0) {
                continue;                               // already reached from an earlier start
            }
            stack.push(start);
            while (!stack.isEmpty()) {
                int u = stack.pop();
                if (comp[u] >= 0) {
                    continue;                           // pushed twice, and reached already
                }
                comp[u] = count;                        // mark when popped, not when pushed
                for (int v : adj.get(u)) {
                    if (comp[v] < 0) {
                        stack.push(v);
                    }
                }
            }
            count++;
        }
        return comp;
    }
    // endregion components

    // region topological
    /** An order where every edge a -> b has a before b, or empty if a cycle makes that impossible. */
    public static Optional<List<Integer>> topologicalOrder(List<List<Integer>> adj) {
        int n = adj.size();
        int[] inDegree = new int[n];                    // edges still waiting to point into each node
        for (List<Integer> out : adj) {
            for (int v : out) {
                inDegree[v]++;
            }
        }
        ArrayDeque<Integer> ready = new ArrayDeque<>();
        for (int v = 0; v < n; v++) {
            if (inDegree[v] == 0) {
                ready.add(v);
            }
        }
        List<Integer> order = new ArrayList<>(n);
        while (!ready.isEmpty()) {
            int u = ready.poll();
            order.add(u);
            for (int v : adj.get(u)) {
                if (--inDegree[v] == 0) {
                    ready.add(v);                       // its last earlier node is placed
                }
            }
        }
        // Nodes never placed are on a cycle, or wait on one.
        return order.size() == n ? Optional.of(order) : Optional.empty();
    }
    // endregion topological
}
