package dev.commercepath.dsa.advancedgraphs;

/**
 * Disjoint sets, also called union-find. Each set is a tree of parent links; its root names the
 * set. Union by size keeps the trees shallow, and path halving makes them shallower as you look.
 */
public final class UnionFind {

    // region fields
    private final int[] parent;
    private final int[] size;
    private int sets;

    /** n items, 0 to n - 1, each in a set of its own. */
    public UnionFind(int n) {
        parent = new int[n];
        size = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
            size[i] = 1;
        }
        sets = n;
    }
    // endregion fields

    // region find
    /** The root of x's set. Each step on the way points a node at its grandparent. */
    public int find(int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]];              // path halving
            x = parent[x];
        }
        return x;
    }
    // endregion find

    // region union
    /** Joins the sets of a and b. Returns false if they were in the same set already. */
    public boolean union(int a, int b) {
        int ra = find(a);
        int rb = find(b);
        if (ra == rb) {
            return false;
        }
        if (size[ra] < size[rb]) {                      // hang the smaller tree under the larger
            int t = ra;
            ra = rb;
            rb = t;
        }
        parent[rb] = ra;
        size[ra] += size[rb];
        sets--;
        return true;
    }
    // endregion union

    public boolean connected(int a, int b) {
        return find(a) == find(b);
    }

    public int sets() {
        return sets;
    }
}
