package dev.commercepath.dsa.trees;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A product category hierarchy built from flat rows, as they come out of a table with a
 * {@code parent_id} column. Each category has at most one parent, so the rows form a tree
 * (or several, a forest). Every method walks with a loop, a stack or a queue, never with
 * recursion, so a deep hierarchy cannot overflow the call stack.
 */
public final class CategoryTree {

    // region model
    /** parentId is null for a top-level category. productCount counts products placed directly in it. */
    public record Category(String id, String parentId, int productCount) {
        public Category {
            Objects.requireNonNull(id, "id");
            if (productCount < 0) {
                throw new IllegalArgumentException("productCount must not be negative: " + id);
            }
        }
    }

    private final Map<String, Category> byId = new HashMap<>();
    private final Map<String, List<String>> children = new HashMap<>();
    private final List<String> roots = new ArrayList<>();
    // endregion model

    // region build
    public CategoryTree(List<Category> rows) {
        for (Category c : rows) {
            if (byId.putIfAbsent(c.id(), c) != null) {
                throw new IllegalArgumentException("Duplicate category id: " + c.id());
            }
        }
        // A second pass, so a child may come before its parent in the rows.
        for (Category c : rows) {
            if (c.parentId() == null) {
                roots.add(c.id());
            } else if (!byId.containsKey(c.parentId())) {
                throw new IllegalArgumentException("Unknown parent " + c.parentId() + " for " + c.id());
            } else {
                children.computeIfAbsent(c.parentId(), k -> new ArrayList<>()).add(c.id());
            }
        }
        // Rows whose parents form a loop, such as a -> b -> a, can never be reached from a root.
        int reached = topDown().size();
        if (reached != byId.size()) {
            throw new IllegalArgumentException((byId.size() - reached) + " categories are in a parent loop");
        }
    }

    /** Breadth-first from every root: each parent comes before all of its children. */
    private List<String> topDown() {
        List<String> order = new ArrayList<>(roots);
        for (int i = 0; i < order.size(); i++) {       // the list is its own queue
            order.addAll(children.getOrDefault(order.get(i), List.of()));
        }
        return order;
    }
    // endregion build

    // region queries
    /** From the top-level category down to this one: what a breadcrumb trail shows. O(depth). */
    public List<String> breadcrumb(String id) {
        requireKnown(id);
        List<String> path = new ArrayList<>();
        for (String at = id; at != null; at = byId.get(at).parentId()) {
            path.add(at);
        }
        Collections.reverse(path);
        return path;
    }

    /** This category and everything below it, depth first: the ids to search for "all footwear". */
    public List<String> subtree(String id) {
        requireKnown(id);
        List<String> out = new ArrayList<>();
        Deque<String> stack = new ArrayDeque<>();
        stack.push(id);
        while (!stack.isEmpty()) {
            String at = stack.pop();
            out.add(at);
            List<String> kids = children.getOrDefault(at, List.of());
            for (int i = kids.size() - 1; i >= 0; i--) {
                stack.push(kids.get(i));               // pushed in reverse, so the first child comes out first
            }
        }
        return out;
    }
    // endregion queries

    // region rollup
    /** Products in each category including all its subcategories, for every category in one O(n) pass. */
    public Map<String, Integer> productCountsWithSubcategories() {
        List<String> order = topDown();
        Map<String, Integer> total = new HashMap<>();
        for (String id : order) {
            total.put(id, byId.get(id).productCount());
        }
        for (int i = order.size() - 1; i >= 0; i--) {   // backwards: every child before its parent
            Category c = byId.get(order.get(i));
            if (c.parentId() != null) {
                total.merge(c.parentId(), total.get(c.id()), Math::addExact);
            }
        }
        return total;
    }
    // endregion rollup

    private void requireKnown(String id) {
        if (!byId.containsKey(id)) {
            throw new IllegalArgumentException("Unknown category: " + id);
        }
    }
}
