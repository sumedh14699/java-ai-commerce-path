package dev.commercepath.dsa.trees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.trees.Trees.Order;
import dev.commercepath.dsa.trees.Trees.TreeNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The same cases are checked against the visualizer in tests/unit/algorithms/trees.test.ts. */
class TreesTest {

    //        40
    //      /    \
    //    20      60
    //   /  \    /  \
    //  10  30  50  70
    private static final TreeNode SAMPLE = Trees.fromLevelOrder(40, 20, 60, 10, 30, 50, 70);

    @Test
    void visitsInAllThreeDepthFirstOrders() {
        assertThat(Trees.depthFirst(SAMPLE, Order.PRE)).containsExactly(40, 20, 10, 30, 60, 50, 70);
        assertThat(Trees.depthFirst(SAMPLE, Order.IN)).containsExactly(10, 20, 30, 40, 50, 60, 70);
        assertThat(Trees.depthFirst(SAMPLE, Order.POST)).containsExactly(10, 30, 20, 50, 70, 60, 40);
        assertThat(Trees.inorderIterative(SAMPLE)).containsExactly(10, 20, 30, 40, 50, 60, 70);
    }

    @Test
    void visitsLevelByLevel() {
        assertThat(Trees.levels(SAMPLE)).containsExactly(List.of(40), List.of(20, 60), List.of(10, 30, 50, 70));
        // 7 -> 3, 11; 3 -> 1, null; 11 -> 9, 14; 1 -> null, 2
        TreeNode gaps = Trees.fromLevelOrder(7, 3, 11, 1, null, 9, 14, null, 2);
        assertThat(Trees.levels(gaps)).containsExactly(List.of(7), List.of(3, 11), List.of(1, 9, 14), List.of(2));
        assertThat(Trees.depthFirst(gaps, Order.IN)).containsExactly(1, 2, 3, 7, 9, 11, 14);
    }

    @Test
    void handlesEmptyAndSingleNodeTrees() {
        TreeNode empty = Trees.fromLevelOrder();
        assertThat(empty).isNull();
        assertThat(Trees.fromLevelOrder((Integer) null)).isNull();
        for (Order order : Order.values()) {
            assertThat(Trees.depthFirst(empty, order)).isEmpty();
        }
        assertThat(Trees.inorderIterative(empty)).isEmpty();
        assertThat(Trees.levels(empty)).isEmpty();
        assertThat(Trees.contains(empty, 1)).isFalse();
        assertThat(Trees.isValidBst(empty)).isTrue();

        TreeNode one = Trees.fromLevelOrder(5);
        for (Order order : Order.values()) {
            assertThat(Trees.depthFirst(one, order)).containsExactly(5);
        }
        assertThat(Trees.levels(one)).containsExactly(List.of(5));
        assertThat(Trees.isValidBst(one)).isTrue();
        assertThat(Trees.kthSmallest(one, 1)).isEqualTo(5);
    }

    @Test
    void readsLevelOrderWithGapsAndRejectsOrphans() {
        TreeNode rightOnly = Trees.fromLevelOrder(1, null, 2, 3);   // 1 -> right 2 -> left 3
        assertThat(Trees.depthFirst(rightOnly, Order.IN)).containsExactly(1, 3, 2);
        assertThat(Trees.depthFirst(Trees.fromLevelOrder(1, null, null, null), Order.PRE)).containsExactly(1);
        assertThatThrownBy(() -> Trees.fromLevelOrder(1, null, null, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Trees.fromLevelOrder(null, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void searchesABinarySearchTree() {
        assertThat(Trees.contains(SAMPLE, 50)).isTrue();
        assertThat(Trees.contains(SAMPLE, 45)).isFalse();
        assertThat(Trees.contains(SAMPLE, 10)).isTrue();
        assertThat(Trees.contains(SAMPLE, 71)).isFalse();
        assertThat(Trees.kthSmallest(SAMPLE, 3)).isEqualTo(30);
        assertThatThrownBy(() -> Trees.kthSmallest(SAMPLE, 8)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Trees.kthSmallest(SAMPLE, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validatesAgainstEveryAncestorNotJustTheParent() {
        assertThat(Trees.isValidBst(SAMPLE)).isTrue();
        // 45 is bigger than its parent 20, but it sits in 40's left subtree.
        TreeNode tooBig = Trees.fromLevelOrder(40, 20, 60, 10, 45, 50, 70);
        assertThat(Trees.isValidBst(tooBig)).isFalse();
        assertThat(Trees.isValidBstBruteForce(tooBig)).isFalse();
        // Duplicates break the strict order on either side.
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(30, 20, 40, 10, 30))).isFalse();
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(20, 20))).isFalse();
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(20, null, 20))).isFalse();
    }

    @Test
    void acceptsTheExtremeIntValues() {
        // A version that uses Integer.MIN_VALUE and MAX_VALUE as "no limit" gets these wrong.
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(Integer.MIN_VALUE))).isTrue();
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(Integer.MAX_VALUE, Integer.MIN_VALUE))).isTrue();
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(Integer.MIN_VALUE, null, Integer.MAX_VALUE))).isTrue();
        assertThat(Trees.isValidBst(Trees.fromLevelOrder(Integer.MIN_VALUE, Integer.MIN_VALUE))).isFalse();
    }

    @Test
    void matchesBruteForceAndReferencesOnRandomTrees() {
        Random random = new Random(7);
        for (int round = 0; round < 2_000; round++) {
            TreeNode root = randomShape(random, random.nextInt(30), 20);
            assertThat(Trees.isValidBst(root)).isEqualTo(Trees.isValidBstBruteForce(root));
            assertThat(Trees.inorderIterative(root)).isEqualTo(Trees.depthFirst(root, Order.IN));
            List<Integer> flat = new ArrayList<>();
            Trees.levels(root).forEach(flat::addAll);
            assertThat(flat).containsExactlyInAnyOrderElementsOf(Trees.depthFirst(root, Order.PRE));
        }
    }

    @Test
    void insertBuildsASearchTreeThatAgreesWithTreeSet() {
        Random random = new Random(11);
        for (int round = 0; round < 500; round++) {
            TreeNode root = null;
            TreeSet<Integer> reference = new TreeSet<>();
            for (int i = 0; i < 60; i++) {
                int v = random.nextInt(50);                 // plenty of duplicates
                root = Trees.insert(root, v);
                reference.add(v);
            }
            assertThat(Trees.isValidBst(root)).isTrue();
            assertThat(Trees.depthFirst(root, Order.IN)).containsExactlyElementsOf(reference);
            for (int v = -1; v <= 50; v++) {
                assertThat(Trees.contains(root, v)).isEqualTo(reference.contains(v));
            }
            int k = 1 + random.nextInt(reference.size());
            assertThat(Trees.kthSmallest(root, k)).isEqualTo(new ArrayList<>(reference).get(k - 1));
        }
    }

    @Test
    void handlesAMillionNodeBalancedTree() {
        int n = 1_000_000;
        TreeNode root = balanced(0, n - 1);
        assertThat(Trees.isValidBst(root)).isTrue();
        assertThat(Trees.levels(root)).hasSize(20);         // 2^20 > 1,000,000 > 2^19
        assertThat(Trees.depthFirst(root, Order.IN)).isEqualTo(IntStream.range(0, n).boxed().toList());
        assertThat(Trees.kthSmallest(root, 500_000)).isEqualTo(499_999);
        assertThat(Trees.contains(root, 999_999)).isTrue();
    }

    @Test
    void iterativeVersionsHandleAHundredThousandLevelChain() {
        // Inserting sorted values builds a chain: every node has only a right child.
        int n = 100_000;
        TreeNode root = new TreeNode(0);
        TreeNode tail = root;
        for (int i = 1; i < n; i++) {
            tail.right = new TreeNode(i);
            tail = tail.right;
        }
        assertThat(Trees.inorderIterative(root)).hasSize(n).endsWith(n - 1);
        assertThat(Trees.levels(root)).hasSize(n);
        assertThat(Trees.contains(root, n - 1)).isTrue();
        assertThat(Trees.kthSmallest(root, n)).isEqualTo(n - 1);
    }

    /** A tree with a random shape and random values, which is a BST only sometimes. */
    private static TreeNode randomShape(Random random, int size, int maxValue) {
        if (size == 0) {
            return null;
        }
        TreeNode node = new TreeNode(random.nextInt(maxValue));
        int leftSize = random.nextInt(size);
        node.left = randomShape(random, leftSize, maxValue);
        node.right = randomShape(random, size - 1 - leftSize, maxValue);
        return node;
    }

    /** A perfectly balanced BST holding lo to hi. Depth about log2(n), so recursion is safe. */
    private static TreeNode balanced(int lo, int hi) {
        if (lo > hi) {
            return null;
        }
        int mid = (lo + hi) >>> 1;
        TreeNode node = new TreeNode(mid);
        node.left = balanced(lo, mid - 1);
        node.right = balanced(mid + 1, hi);
        return node;
    }
}
