package dev.commercepath.dsa.dp;

/**
 * Dynamic programming on a grid of subproblems: entry [i][j] answers the question for the first
 * i characters of one string and the first j of another, or the first i items and a budget of j.
 */
public final class GridDp {

    private GridDp() {
    }

    // region brute-force
    /** Longest common subsequence by plain recursion: two branches on every mismatch, so exponential. */
    public static int lcsByRecursion(String a, String b) {
        return lcs(a, b, a.length(), b.length());
    }

    private static int lcs(String a, String b, int i, int j) {
        if (i == 0 || j == 0) {
            return 0;
        }
        if (a.charAt(i - 1) == b.charAt(j - 1)) {
            return lcs(a, b, i - 1, j - 1) + 1;
        }
        return Math.max(lcs(a, b, i - 1, j), lcs(a, b, i, j - 1));
    }
    // endregion brute-force

    // region lcs
    /** One longest common subsequence of a and b, rebuilt from the table. */
    public static String longestCommonSubsequence(String a, String b) {
        int[][] len = new int[a.length() + 1][b.length() + 1];   // len[i][j]: for a's first i and b's first j
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                len[i][j] = a.charAt(i - 1) == b.charAt(j - 1)
                    ? len[i - 1][j - 1] + 1                         // match: extend the diagonal
                    : Math.max(len[i - 1][j], len[i][j - 1]);       // drop a's last, or b's last
            }
        }
        StringBuilder out = new StringBuilder();
        for (int i = a.length(), j = b.length(); i > 0 && j > 0; ) { // walk back from the corner
            if (a.charAt(i - 1) == b.charAt(j - 1)) {
                out.append(a.charAt(i - 1));
                i--;
                j--;
            } else if (len[i - 1][j] >= len[i][j - 1]) {
                i--;
            } else {
                j--;
            }
        }
        return out.reverse().toString();
    }
    // endregion lcs

    // region edit
    /** Fewest single-character inserts, deletes and replacements that turn a into b (Levenshtein). */
    public static int editDistance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;                                // delete all of a's first i
        }
        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;                                // insert all of b's first j
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int replace = d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                int delete = d[i - 1][j] + 1;
                int insert = d[i][j - 1] + 1;
                d[i][j] = Math.min(replace, Math.min(delete, insert));
            }
        }
        return d[a.length()][b.length()];
    }
    // endregion edit

    // region paths
    /** Paths from the top-left to the bottom-right cell, moving right or down through open cells only. */
    public static long paths(boolean[][] open) {
        if (open.length == 0 || open[0].length == 0) {
            return 0;
        }
        long[][] ways = new long[open.length][open[0].length];
        for (int r = 0; r < open.length; r++) {
            for (int c = 0; c < open[0].length; c++) {
                if (!open[r][c]) {
                    continue;                           // a blocked cell has no paths through it
                }
                if (r == 0 && c == 0) {
                    ways[r][c] = 1;
                    continue;
                }
                long fromAbove = r > 0 ? ways[r - 1][c] : 0;
                long fromLeft = c > 0 ? ways[r][c - 1] : 0;
                ways[r][c] = Math.addExact(fromAbove, fromLeft);
            }
        }
        return ways[open.length - 1][open[0].length - 1];
    }
    // endregion paths

    // region knapsack
    /** The most value from items, each used at most once, with total weight at most capacity. */
    public static int knapsack(int[] weights, int[] values, int capacity) {
        int n = weights.length;
        int[][] best = new int[n + 1][capacity + 1];   // best[i][c]: first i items, capacity c
        for (int i = 1; i <= n; i++) {
            for (int c = 0; c <= capacity; c++) {
                best[i][c] = best[i - 1][c];            // leave item i - 1 out
                if (weights[i - 1] <= c) {              // or put it in, if it fits
                    best[i][c] = Math.max(best[i][c], best[i - 1][c - weights[i - 1]] + values[i - 1]);
                }
            }
        }
        return best[n][capacity];
    }

    /** The same answer with one row: go down through the capacities so each item is counted once. */
    public static int knapsackOneRow(int[] weights, int[] values, int capacity) {
        int[] best = new int[capacity + 1];
        for (int i = 0; i < weights.length; i++) {
            for (int c = capacity; c >= weights[i]; c--) {   // downwards: best[c - w] is still last row's
                best[c] = Math.max(best[c], best[c - weights[i]] + values[i]);
            }
        }
        return best[capacity];
    }
    // endregion knapsack
}
