package dev.commercepath.dsa.advancedgraphs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A minimum spanning tree joins every node with the least total cost and no cycles. Kruskal's
 * algorithm takes the cheapest links first and skips any link whose ends are joined already.
 */
public final class SpanningTree {

    private SpanningTree() {
    }

    // region model
    public record Link(int a, int b, long cost) {
    }

    public record Tree(List<Link> links, long total) {
    }
    // endregion model

    // region kruskal
    /** The cheapest set of links that joins all n nodes, or empty if some node cannot be joined. */
    public static Optional<Tree> kruskal(int n, List<Link> links) {
        for (Link link : links) {
            if (link.a() < 0 || link.a() >= n || link.b() < 0 || link.b() >= n) {
                throw new IllegalArgumentException("A link needs two nodes from 0 to " + (n - 1) + ": " + link);
            }
        }
        List<Link> sorted = new ArrayList<>(links);
        sorted.sort(Comparator.comparingLong(Link::cost).thenComparingInt(Link::a).thenComparingInt(Link::b));
        UnionFind sets = new UnionFind(n);
        List<Link> chosen = new ArrayList<>();
        long total = 0;
        for (Link link : sorted) {
            if (chosen.size() == n - 1) {
                break;                                  // a tree on n nodes has n - 1 links
            }
            if (sets.union(link.a(), link.b())) {       // false: the ends are joined, so it would close a cycle
                chosen.add(link);
                total += link.cost();
            }
        }
        return sets.sets() <= 1 ? Optional.of(new Tree(List.copyOf(chosen), total)) : Optional.empty();
    }
    // endregion kruskal
}
