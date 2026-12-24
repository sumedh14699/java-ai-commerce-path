package dev.commercepath.java.jvm;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** How deep is a category in the tree? Category data comes from people, so it can contain a loop. */
public final class CategoryDepth {

    private CategoryDepth() {}

    // region depth
    /**
     * Walks up the parent links with a loop instead of recursion, so a deep tree cannot overflow the
     * thread's stack, and remembers what it has seen, so a loop in the data fails with a clear message.
     */
    public static int depth(Map<String, String> parentOf, String category) {
        Set<String> seen = new HashSet<>();
        int depth = 0;
        String current = category;
        while (parentOf.containsKey(current)) {
            if (!seen.add(current)) {
                throw new IllegalStateException("category loop at " + current);
            }
            current = parentOf.get(current);
            depth++;
        }
        return depth;
    }
    // endregion depth
}
