package dev.commercepath.dsa.advancedgraphs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.Test;

class UnionFindTest {

    @Test
    void joinsSetsAndReportsWhetherAJoinHappened() {
        UnionFind sets = new UnionFind(5);
        assertThat(sets.sets()).isEqualTo(5);
        assertThat(sets.union(0, 1)).isTrue();
        assertThat(sets.union(3, 4)).isTrue();
        assertThat(sets.union(1, 0)).isFalse();                 // already together
        assertThat(sets.connected(0, 1)).isTrue();
        assertThat(sets.connected(1, 3)).isFalse();
        assertThat(sets.union(1, 4)).isTrue();
        assertThat(sets.connected(0, 3)).isTrue();
        assertThat(sets.sets()).isEqualTo(2);                   // {0, 1, 3, 4} and {2}
    }

    @Test
    void handlesNoItemsOneItemAndSelfJoins() {
        assertThat(new UnionFind(0).sets()).isZero();
        UnionFind one = new UnionFind(1);
        assertThat(one.union(0, 0)).isFalse();
        assertThat(one.find(0)).isZero();
        assertThat(one.sets()).isOne();
    }

    @Test
    void agreesWithRelabellingEveryItem() {
        Random random = new Random(127);
        for (int round = 0; round < 200; round++) {
            int n = 1 + random.nextInt(12);
            UnionFind sets = new UnionFind(n);
            int[] label = new int[n];                           // the slow way: relabel a whole set on each join
            for (int i = 0; i < n; i++) {
                label[i] = i;
            }
            for (int op = 0; op < 30; op++) {
                int a = random.nextInt(n);
                int b = random.nextInt(n);
                boolean apart = label[a] != label[b];
                assertThat(sets.union(a, b)).isEqualTo(apart);
                if (apart) {
                    int from = label[b];
                    for (int i = 0; i < n; i++) {
                        if (label[i] == from) {
                            label[i] = label[a];
                        }
                    }
                }
                int x = random.nextInt(n);
                int y = random.nextInt(n);
                assertThat(sets.connected(x, y)).isEqualTo(label[x] == label[y]);
            }
            assertThat(sets.sets()).isEqualTo((int) java.util.Arrays.stream(label).distinct().count());
        }
    }

    @Test
    void handlesAMillionItems() {
        int n = 1_000_000;
        UnionFind sets = new UnionFind(n);
        for (int i = 0; i + 1 < n; i++) {
            sets.union(i, i + 1);
        }
        assertThat(sets.connected(0, n - 1)).isTrue();
        assertThat(sets.sets()).isOne();
    }
}
