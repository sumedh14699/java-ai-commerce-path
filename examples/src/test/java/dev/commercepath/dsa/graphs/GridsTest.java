package dev.commercepath.dsa.graphs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GridsTest {

    /** '#' is land (or open), '.' is water (or blocked). */
    private static boolean[][] grid(String... rows) {
        boolean[][] g = new boolean[rows.length][];
        for (int r = 0; r < rows.length; r++) {
            g[r] = new boolean[rows[r].length()];
            for (int c = 0; c < rows[r].length(); c++) {
                g[r][c] = rows[r].charAt(c) == '#';
            }
        }
        return g;
    }

    @Test
    void countsIslandsJoinedUpDownLeftOrRight() {
        boolean[][] map = grid(
            "##..#",
            "#...#",
            "..#..",
            "....#");
        assertThat(Grids.islands(map)).isEqualTo(4);
        assertThat(Grids.islands(grid("#.#", ".#.", "#.#"))).isEqualTo(5);   // corners do not join
        assertThat(map[0][0]).isTrue();                                     // the grid is not changed
    }

    @Test
    void handlesEmptyOneCellAndBadGrids() {
        assertThat(Grids.islands(new boolean[0][])).isZero();
        assertThat(Grids.islands(grid(""))).isZero();
        assertThat(Grids.islands(grid("#"))).isOne();
        assertThat(Grids.islands(grid("."))).isZero();
        assertThatIllegalArgumentException().isThrownBy(() -> Grids.islands(grid("##", "#")));
    }

    @Test
    void measuresStepsFromTheNearestSource() {
        boolean[][] open = grid(
            "###.#",
            "#.#.#",
            "#####");
        int[][] steps = Grids.stepsFromNearest(open, new int[][] {{0, 0}, {0, 4}});
        assertThat(steps[0]).containsExactly(0, 1, 2, -1, 0);
        assertThat(steps[1]).containsExactly(1, -1, 3, -1, 1);
        assertThat(steps[2]).containsExactly(2, 3, 4, 3, 2);
        assertThat(Grids.stepsFromNearest(open, new int[][] {})[0]).containsOnly(-1);
        assertThatIllegalArgumentException().isThrownBy(() -> Grids.stepsFromNearest(open, new int[][] {{0, 3}}));
        assertThatIllegalArgumentException().isThrownBy(() -> Grids.stepsFromNearest(open, new int[][] {{3, 0}}));
    }

    @Test
    void agreesWithTheSameGridAsAGraph() {
        Random random = new Random(83);
        for (int round = 0; round < 300; round++) {
            int rows = 1 + random.nextInt(6);
            int cols = 1 + random.nextInt(6);
            boolean[][] open = new boolean[rows][cols];
            List<int[]> openCells = new ArrayList<>();
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    open[r][c] = random.nextInt(3) > 0;
                    if (open[r][c]) {
                        openCells.add(new int[] {r, c});
                    }
                }
            }
            // The same grid as an explicit graph: node r * cols + c, with edges right and down.
            List<int[]> edges = new ArrayList<>();
            for (int[] cell : openCells) {
                int r = cell[0];
                int c = cell[1];
                if (c + 1 < cols && open[r][c + 1]) {
                    edges.add(new int[] {r * cols + c, r * cols + c + 1});
                }
                if (r + 1 < rows && open[r + 1][c]) {
                    edges.add(new int[] {r * cols + c, (r + 1) * cols + c});
                }
            }
            List<List<Integer>> g = Graphs.undirected(rows * cols, edges.toArray(int[][]::new));
            int[] comp = Graphs.components(g);
            long islands = openCells.stream().mapToInt(cell -> comp[cell[0] * cols + cell[1]]).distinct().count();
            assertThat(Grids.islands(open)).isEqualTo(islands);
            if (openCells.isEmpty()) {
                continue;
            }
            int[] a = openCells.get(random.nextInt(openCells.size()));
            int[] b = openCells.get(random.nextInt(openCells.size()));
            int[] dist = Graphs.distances(g, a[0] * cols + a[1], b[0] * cols + b[1]);
            int[][] steps = Grids.stepsFromNearest(open, new int[][] {a, b});
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    assertThat(steps[r][c]).isEqualTo(open[r][c] ? dist[r * cols + c] : -1);
                }
            }
        }
    }

    @Test
    void handlesAMillionCellsOfLand() {
        boolean[][] land = new boolean[1000][1000];
        for (boolean[] row : land) {
            java.util.Arrays.fill(row, true);
        }
        assertThat(Grids.islands(land)).isOne();                // a stack, so no overflow
        assertThat(Grids.stepsFromNearest(land, new int[][] {{0, 0}})[999][999]).isEqualTo(1998);
    }
}
