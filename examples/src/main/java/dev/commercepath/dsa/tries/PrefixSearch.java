package dev.commercepath.dsa.tries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Prefix lookups without a trie, to compare against. */
public final class PrefixSearch {

    private PrefixSearch() {
    }

    // region brute-force
    /** Check every word: O(n * m) per query for n words of length up to m, then sort the matches. */
    public static List<String> bruteForce(List<String> words, String prefix, int limit) {
        return words.stream()
            .filter(w -> w.startsWith(prefix))
            .distinct()
            .sorted()
            .limit(Math.max(0, limit))
            .toList();
    }
    // endregion brute-force

    // region sorted
    /**
     * In a sorted array, every word with a given prefix sits in one block. Binary search finds the
     * first word not below the prefix, then the matches follow. O(m log n) to find the block.
     */
    public static List<String> inSortedArray(String[] sorted, String prefix, int limit) {
        int lo = 0;
        int hi = sorted.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted[mid].compareTo(prefix) < 0) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        List<String> out = new ArrayList<>();
        for (int i = lo; i < sorted.length && out.size() < limit && sorted[i].startsWith(prefix); i++) {
            if (out.isEmpty() || !out.get(out.size() - 1).equals(sorted[i])) {
                out.add(sorted[i]);
            }
        }
        return out;
    }
    // endregion sorted

    /** Sorts a copy, for inSortedArray. */
    public static String[] sortedCopy(List<String> words) {
        String[] sorted = words.toArray(String[]::new);
        Arrays.sort(sorted);
        return sorted;
    }
}
