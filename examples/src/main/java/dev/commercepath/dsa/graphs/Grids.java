package dev.commercepath.dsa.graphs;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * A grid is a graph too: each cell is a node, with edges to the cells up, down, left and right.
 * There is no need to build adjacency lists; the neighbours are worked out from the position.
 */
public final class Grids {

    private Grids() {
    }

    // region neighbours
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};   // down, up, right, left

    private static boolean inside(boolean[][] grid, int r, int c) {
        return r >= 0 && r < grid.length && c >= 0 && c < grid[r].length;
    }
    // endregion neighbours

    // region islands
    /** Groups of land cells joined up, down, left or right. The grid itself is not changed. */
    public static int islands(boolean[][] land) {
        checkRectangular(land);
        boolean[][] seen = new boolean[land.length][];
        for (int r = 0; r < land.length; r++) {
            seen[r] = new boolean[land[r].length];
        }
        ArrayDeque<int[]> stack = new ArrayDeque<>();
        int count = 0;
        for (int r = 0; r < land.length; r++) {
            for (int c = 0; c < land[r].length; c++) {
                if (!land[r][c] || seen[r][c]) {
                    continue;
                }
                count++;                                // a new island: mark all of it
                // Marking on push, as BFS does, keeps the stack small. The order is then not
                // depth-first, but counting islands only needs to know which cells are reachable.
                seen[r][c] = true;
                stack.push(new int[] {r, c});
                while (!stack.isEmpty()) {
                    int[] cell = stack.pop();
                    for (int[] step : STEPS) {
                        int nr = cell[0] + step[0];
                        int nc = cell[1] + step[1];
                        if (inside(land, nr, nc) && land[nr][nc] && !seen[nr][nc]) {
                            seen[nr][nc] = true;
                            stack.push(new int[] {nr, nc});
                        }
                    }
                }
            }
        }
        return count;
    }
    // endregion islands

    // region multi-source
    /**
     * Steps from each open cell to the nearest source, moving only through open cells; -1 for
     * blocked or unreachable cells. All sources start in the queue together, at distance 0.
     */
    public static int[][] stepsFromNearest(boolean[][] open, int[][] sources) {
        checkRectangular(open);
        int[][] dist = new int[open.length][];
        for (int r = 0; r < open.length; r++) {
            dist[r] = new int[open[r].length];
            Arrays.fill(dist[r], -1);
        }
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (int[] s : sources) {
            if (s.length != 2 || !inside(open, s[0], s[1]) || !open[s[0]][s[1]]) {
                throw new IllegalArgumentException("A source must be an open cell: " + Arrays.toString(s));
            }
            if (dist[s[0]][s[1]] < 0) {
                dist[s[0]][s[1]] = 0;
                queue.add(s);
            }
        }
        while (!queue.isEmpty()) {
            int[] cell = queue.poll();
            for (int[] step : STEPS) {
                int nr = cell[0] + step[0];
                int nc = cell[1] + step[1];
                if (inside(open, nr, nc) && open[nr][nc] && dist[nr][nc] < 0) {
                    dist[nr][nc] = dist[cell[0]][cell[1]] + 1;
                    queue.add(new int[] {nr, nc});
                }
            }
        }
        return dist;
    }
    // endregion multi-source

    private static void checkRectangular(boolean[][] grid) {
        for (boolean[] row : grid) {
            if (row.length != grid[0].length) {
                throw new IllegalArgumentException("Every row must have the same length");
            }
        }
    }
}
