package dev.commercepath.dsa.advancedgraphs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.advancedgraphs.SpanningTree.Link;
import dev.commercepath.dsa.advancedgraphs.SpanningTree.Tree;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The same links are checked against the visualizer in tests/unit/algorithms/graphs-advanced.test.ts. */
class SpanningTreeTest {

    @Test
    void takesTheCheapestLinksThatDoNotCloseACycle() {
        // A-B 4, A-C 1, C-B 2, B-D 5, C-D 8, D-E 3, B-E 7, with A to E numbered 0 to 4.
        List<Link> links = List.of(new Link(0, 1, 4), new Link(0, 2, 1), new Link(2, 1, 2), new Link(1, 3, 5),
            new Link(2, 3, 8), new Link(3, 4, 3), new Link(1, 4, 7));
        Tree tree = SpanningTree.kruskal(5, links).orElseThrow();
        assertThat(tree.links()).containsExactly(new Link(0, 2, 1), new Link(2, 1, 2), new Link(3, 4, 3), new Link(1, 3, 5));
        assertThat(tree.total()).isEqualTo(11);                 // A-B 4 is skipped: A and B are joined through C
    }

    @Test
    void handlesNoNodesOneNodeGapsAndBadLinks() {
        assertThat(SpanningTree.kruskal(0, List.of())).contains(new Tree(List.of(), 0));
        assertThat(SpanningTree.kruskal(1, List.of())).contains(new Tree(List.of(), 0));
        assertThat(SpanningTree.kruskal(3, List.of(new Link(0, 1, 2)))).isEmpty();          // node 2 cannot be joined
        assertThat(SpanningTree.kruskal(2, List.of(new Link(0, 1, 9), new Link(1, 0, 3), new Link(0, 0, 1))))
            .contains(new Tree(List.of(new Link(1, 0, 3)), 3));                            // repeats and a self link
        assertThatIllegalArgumentException().isThrownBy(() -> SpanningTree.kruskal(2, List.of(new Link(0, 2, 1))));
    }

    @Test
    void agreesWithTryingEveryChoiceOfLinks() {
        Random random = new Random(131);
        for (int round = 0; round < 300; round++) {
            int n = 1 + random.nextInt(6);
            List<Link> links = new ArrayList<>();
            int count = random.nextInt(10);
            for (int i = 0; i < count; i++) {
                links.add(new Link(random.nextInt(n), random.nextInt(n), random.nextInt(10)));
            }
            Optional<Tree> tree = SpanningTree.kruskal(n, links);
            Optional<Long> best = cheapestByTryingAll(n, links);
            assertThat(tree.map(Tree::total)).isEqualTo(best);
            tree.ifPresent(t -> {
                assertThat(t.links()).hasSize(n - 1);
                UnionFind sets = new UnionFind(n);
                t.links().forEach(l -> sets.union(l.a(), l.b()));
                assertThat(sets.sets()).isOne();
            });
        }
    }

    /** Every subset of n - 1 links that joins all n nodes; the cheapest total. Exponential, so small n only. */
    private static Optional<Long> cheapestByTryingAll(int n, List<Link> links) {
        if (n <= 1) {
            return Optional.of(0L);
        }
        Long best = null;
        for (int mask = 0; mask < 1 << links.size(); mask++) {
            if (Integer.bitCount(mask) != n - 1) {
                continue;
            }
            UnionFind sets = new UnionFind(n);
            long total = 0;
            for (int i = 0; i < links.size(); i++) {
                if ((mask & 1 << i) != 0) {
                    sets.union(links.get(i).a(), links.get(i).b());
                    total += links.get(i).cost();
                }
            }
            if (sets.sets() == 1 && (best == null || total < best)) {
                best = total;
            }
        }
        return Optional.ofNullable(best);
    }
}
