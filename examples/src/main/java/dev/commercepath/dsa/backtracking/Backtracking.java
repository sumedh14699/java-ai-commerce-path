package dev.commercepath.dsa.backtracking;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Backtracking templates. Each one walks a tree of choices depth-first: make a choice, explore
 * everything that follows from it, then undo it and try the next. Pruning stops a branch as soon
 * as it cannot lead to an answer.
 */
public final class Backtracking {

    private Backtracking() {
    }

    // region brute-force
    /** Every subset, by counting: bit i of mask says whether values[i] is in. Always 2^n subsets. */
    public static List<List<Integer>> subsetsByBitmask(int[] values) {
        if (values.length > 30) {
            throw new IllegalArgumentException("2^" + values.length + " subsets is too many");
        }
        List<List<Integer>> out = new ArrayList<>();
        for (int mask = 0; mask < 1 << values.length; mask++) {
            List<Integer> subset = new ArrayList<>();
            for (int i = 0; i < values.length; i++) {
                if ((mask & 1 << i) != 0) {
                    subset.add(values[i]);
                }
            }
            out.add(subset);
        }
        return out;
    }
    // endregion brute-force

    // region subsets
    /** Every subset: for each value, branch on "take it" and "skip it". Each leaf is one subset. */
    public static List<List<Integer>> subsets(int[] values) {
        List<List<Integer>> out = new ArrayList<>();
        subsets(values, 0, new ArrayList<>(), out);
        return out;
    }

    private static void subsets(int[] values, int i, List<Integer> path, List<List<Integer>> out) {
        if (i == values.length) {
            out.add(List.copyOf(path));                 // copy: path keeps changing after this
            return;
        }
        path.add(values[i]);                            // choose
        subsets(values, i + 1, path, out);              // explore
        path.remove(path.size() - 1);                   // undo
        subsets(values, i + 1, path, out);              // the other branch: skip values[i]
    }
    // endregion subsets

    // region permutations
    public static List<List<Integer>> permutations(int[] values) {
        List<List<Integer>> out = new ArrayList<>();
        permute(values, new boolean[values.length], new ArrayList<>(), out);
        return out;
    }

    private static void permute(int[] values, boolean[] used, List<Integer> path, List<List<Integer>> out) {
        if (path.size() == values.length) {
            out.add(List.copyOf(path));
            return;
        }
        for (int i = 0; i < values.length; i++) {
            if (used[i]) {
                continue;
            }
            used[i] = true;                             // choose
            path.add(values[i]);
            permute(values, used, path, out);           // explore
            path.remove(path.size() - 1);               // undo both changes
            used[i] = false;
        }
    }
    // endregion permutations

    // region combination-sum
    /** Combinations of candidates (each usable many times) that add up to target. */
    public static List<List<Integer>> combinationSum(int[] candidates, int target) {
        for (int c : candidates) {
            if (c <= 0) {
                throw new IllegalArgumentException("candidates must be positive, or the search never ends: " + c);
            }
        }
        int[] sorted = candidates.clone();
        Arrays.sort(sorted);                            // sorted, so one value too big means all later ones are
        List<List<Integer>> out = new ArrayList<>();
        combine(sorted, 0, target, new ArrayList<>(), out);
        return out;
    }

    private static void combine(int[] sorted, int start, int remaining, List<Integer> path, List<List<Integer>> out) {
        if (remaining == 0) {
            out.add(List.copyOf(path));
            return;
        }
        for (int i = start; i < sorted.length; i++) {
            if (sorted[i] > remaining) {
                break;                                  // prune: this and every later candidate overshoot
            }
            if (i > start && sorted[i] == sorted[i - 1]) {
                continue;                               // a repeated candidate would repeat combinations
            }
            path.add(sorted[i]);
            combine(sorted, i, remaining - sorted[i], path, out);   // i, not i + 1: it may be used again
            path.remove(path.size() - 1);
        }
    }
    // endregion combination-sum

    // region queens
    /** Ways to place n queens so none attack another: one per row, with columns and diagonals tracked. */
    public static int countQueens(int n) {
        return place(0, n, new boolean[n], new boolean[2 * n], new boolean[2 * n]);
    }

    private static int place(int row, int n, boolean[] cols, boolean[] diag, boolean[] anti) {
        if (row == n) {
            return 1;
        }
        int ways = 0;
        for (int c = 0; c < n; c++) {
            int d = row - c + n;                        // same on every square of one diagonal
            int a = row + c;                            // same on every square of one anti-diagonal
            if (cols[c] || diag[d] || anti[a]) {
                continue;                               // prune: attacked
            }
            cols[c] = diag[d] = anti[a] = true;
            ways += place(row + 1, n, cols, diag, anti);
            cols[c] = diag[d] = anti[a] = false;
        }
        return ways;
    }
    // endregion queens
}
