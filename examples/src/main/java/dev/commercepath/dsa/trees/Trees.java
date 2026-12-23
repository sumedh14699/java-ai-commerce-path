package dev.commercepath.dsa.trees;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Binary tree templates: depth-first in three orders, breadth-first by level, and the binary
 * search tree operations. The recursive versions are the clearest to read. The iterative ones
 * keep their own stack or queue, so a very deep tree cannot overflow the call stack.
 */
public final class Trees {

    private Trees() {
    }

    // region node
    public static final class TreeNode {
        final int value;
        TreeNode left;
        TreeNode right;

        TreeNode(int value) {
            this.value = value;
        }
    }
    // endregion node

    /**
     * Builds a tree from level order, root first, with {@code null} for a missing child: the
     * format LeetCode uses. A value after the last possible parent is rejected.
     */
    public static TreeNode fromLevelOrder(Integer... values) {
        if (values.length == 0 || values[0] == null) {
            for (Integer v : values) {
                if (v != null) {
                    throw new IllegalArgumentException("The root is null, so " + v + " has no parent");
                }
            }
            return null;
        }
        TreeNode root = new TreeNode(values[0]);
        Deque<TreeNode> parents = new ArrayDeque<>();
        parents.add(root);
        int i = 1;
        while (i < values.length) {
            TreeNode parent = parents.poll();
            if (parent == null) {
                for (; i < values.length; i++) {
                    if (values[i] != null) {
                        throw new IllegalArgumentException(values[i] + " has no parent");
                    }
                }
                break;
            }
            Integer leftValue = values[i++];
            if (leftValue != null) {
                parent.left = new TreeNode(leftValue);
                parents.add(parent.left);
            }
            if (i < values.length) {
                Integer rightValue = values[i++];
                if (rightValue != null) {
                    parent.right = new TreeNode(rightValue);
                    parents.add(parent.right);
                }
            }
        }
        return root;
    }

    // region dfs
    public enum Order { PRE, IN, POST }

    public static List<Integer> depthFirst(TreeNode root, Order order) {
        List<Integer> out = new ArrayList<>();
        depthFirst(root, order, out);
        return out;
    }

    private static void depthFirst(TreeNode node, Order order, List<Integer> out) {
        if (node == null) {
            return;                                     // an empty subtree: nothing to visit
        }
        if (order == Order.PRE) {
            out.add(node.value);                        // before both children
        }
        depthFirst(node.left, order, out);
        if (order == Order.IN) {
            out.add(node.value);                        // between them
        }
        depthFirst(node.right, order, out);
        if (order == Order.POST) {
            out.add(node.value);                        // after both children
        }
    }
    // endregion dfs

    // region iterative
    /** In-order with an explicit stack: the same visits, with no recursion at all. */
    public static List<Integer> inorderIterative(TreeNode root) {
        List<Integer> out = new ArrayList<>();
        Deque<TreeNode> stack = new ArrayDeque<>();
        TreeNode node = root;
        while (node != null || !stack.isEmpty()) {
            while (node != null) {                      // go as far left as possible
                stack.push(node);
                node = node.left;
            }
            node = stack.pop();                         // nothing smaller is left unvisited
            out.add(node.value);
            node = node.right;
        }
        return out;
    }
    // endregion iterative

    // region bfs
    /** Breadth-first: one list per level, top to bottom, each level left to right. */
    public static List<List<Integer>> levels(TreeNode root) {
        List<List<Integer>> levels = new ArrayList<>();
        if (root == null) {
            return levels;
        }
        Deque<TreeNode> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            int size = queue.size();                    // exactly one level is queued
            List<Integer> level = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                TreeNode node = queue.remove();
                level.add(node.value);
                if (node.left != null) {                // ArrayDeque refuses null
                    queue.add(node.left);
                }
                if (node.right != null) {
                    queue.add(node.right);
                }
            }
            levels.add(level);
        }
        return levels;
    }
    // endregion bfs

    // region search
    /** Binary search tree lookup: one comparison per level, so O(height). */
    public static boolean contains(TreeNode root, int target) {
        TreeNode node = root;
        while (node != null) {
            if (target == node.value) {
                return true;
            }
            node = target < node.value ? node.left : node.right;
        }
        return false;
    }

    /** Adds a value to a binary search tree and returns the root. A value already there is ignored. */
    public static TreeNode insert(TreeNode root, int value) {
        TreeNode fresh = new TreeNode(value);
        if (root == null) {
            return fresh;
        }
        TreeNode node = root;
        while (true) {
            if (value == node.value) {
                return root;
            }
            if (value < node.value) {
                if (node.left == null) {
                    node.left = fresh;
                    return root;
                }
                node = node.left;
            } else {
                if (node.right == null) {
                    node.right = fresh;
                    return root;
                }
                node = node.right;
            }
        }
    }
    // endregion search

    // region brute-force
    /** Compares every node with every value in its subtrees: O(n * height). */
    public static boolean isValidBstBruteForce(TreeNode node) {
        if (node == null) {
            return true;
        }
        for (int v : depthFirst(node.left, Order.PRE)) {
            if (v >= node.value) {
                return false;
            }
        }
        for (int v : depthFirst(node.right, Order.PRE)) {
            if (v <= node.value) {
                return false;
            }
        }
        return isValidBstBruteForce(node.left) && isValidBstBruteForce(node.right);
    }
    // endregion brute-force

    // region validate
    /** True if every value is above everything to its left and below everything to its right. */
    public static boolean isValidBst(TreeNode root) {
        return within(root, null, null);
    }

    /** null means no limit on that side. Using Integer.MIN_VALUE instead would reject a real MIN_VALUE. */
    private static boolean within(TreeNode node, Integer low, Integer high) {
        if (node == null) {
            return true;
        }
        if ((low != null && node.value <= low) || (high != null && node.value >= high)) {
            return false;
        }
        return within(node.left, low, node.value)       // everything on the left must stay below this value
            && within(node.right, node.value, high);    // and everything on the right above it
    }
    // endregion validate

    // region kth
    /** The kth smallest value, counting from 1: stop an in-order walk after k visits. */
    public static int kthSmallest(TreeNode root, int k) {
        if (k < 1) {
            throw new IllegalArgumentException("k must be at least 1, got " + k);
        }
        Deque<TreeNode> stack = new ArrayDeque<>();
        TreeNode node = root;
        int seen = 0;
        while (node != null || !stack.isEmpty()) {
            while (node != null) {
                stack.push(node);
                node = node.left;
            }
            node = stack.pop();
            if (++seen == k) {
                return node.value;
            }
            node = node.right;
        }
        throw new IllegalArgumentException("The tree has only " + seen + " values, fewer than k = " + k);
    }
    // endregion kth
}
