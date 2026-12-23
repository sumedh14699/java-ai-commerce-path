package dev.commercepath.dsa.trees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.dsa.trees.CategoryTree.Category;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CategoryTreeTest {

    // region usage
    // all
    // ├── footwear
    // │   ├── running (12 products)
    // │   │   └── trail (5)
    // │   └── sandals (7)
    // └── apparel (3)
    //     ├── tees (20)
    //     └── jackets (4)
    private static final List<Category> ROWS = List.of(
        new Category("trail", "running", 5),          // a child may come before its parent
        new Category("all", null, 0),
        new Category("footwear", "all", 0),
        new Category("running", "footwear", 12),
        new Category("sandals", "footwear", 7),
        new Category("apparel", "all", 3),
        new Category("tees", "apparel", 20),
        new Category("jackets", "apparel", 4));

    @Test
    void answersTheQuestionsAShopAsks() {
        CategoryTree tree = new CategoryTree(ROWS);
        assertThat(tree.breadcrumb("trail")).containsExactly("all", "footwear", "running", "trail");
        assertThat(tree.subtree("footwear")).containsExactly("footwear", "running", "trail", "sandals");

        Map<String, Integer> counts = tree.productCountsWithSubcategories();
        assertThat(counts.get("running")).isEqualTo(17);
        assertThat(counts.get("footwear")).isEqualTo(24);
        assertThat(counts.get("apparel")).isEqualTo(27);
        assertThat(counts.get("all")).isEqualTo(51);
    }
    // endregion usage

    @Test
    void handlesOneCategoryAndSeveralRoots() {
        CategoryTree one = new CategoryTree(List.of(new Category("all", null, 2)));
        assertThat(one.breadcrumb("all")).containsExactly("all");
        assertThat(one.subtree("all")).containsExactly("all");
        assertThat(one.productCountsWithSubcategories()).containsEntry("all", 2);

        CategoryTree forest = new CategoryTree(List.of(
            new Category("men", null, 1), new Category("women", null, 2), new Category("shoes", "women", 3)));
        assertThat(forest.productCountsWithSubcategories()).containsEntry("men", 1).containsEntry("women", 5);
        assertThat(new CategoryTree(List.of()).productCountsWithSubcategories()).isEmpty();
    }

    @Test
    void rejectsBadRows() {
        assertThatThrownBy(() -> new CategoryTree(List.of(new Category("a", null, 0), new Category("a", null, 0))))
            .hasMessageContaining("Duplicate");
        assertThatThrownBy(() -> new CategoryTree(List.of(new Category("a", "missing", 0))))
            .hasMessageContaining("Unknown parent");
        assertThatThrownBy(() -> new CategoryTree(List.of(
            new Category("root", null, 0), new Category("a", "b", 0), new Category("b", "a", 0))))
            .hasMessageContaining("2 categories are in a parent loop");
        assertThatThrownBy(() -> new CategoryTree(List.of(new Category("self", "self", 0))))
            .hasMessageContaining("parent loop");
        assertThatThrownBy(() -> new CategoryTree(ROWS).subtree("nope")).hasMessageContaining("Unknown category");
        assertThatThrownBy(() -> new Category("a", null, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void handlesAHundredThousandLevelsWithoutRecursion() {
        int n = 100_000;
        List<Category> rows = new ArrayList<>();
        rows.add(new Category("c0", null, 1));
        for (int i = 1; i < n; i++) {
            rows.add(new Category("c" + i, "c" + (i - 1), 1));
        }
        Collections.shuffle(rows, new Random(3));
        CategoryTree tree = new CategoryTree(rows);
        assertThat(tree.breadcrumb("c" + (n - 1))).hasSize(n).startsWith("c0");
        assertThat(tree.subtree("c0")).hasSize(n);
        assertThat(tree.productCountsWithSubcategories()).containsEntry("c0", n).containsEntry("c" + (n - 1), 1);
    }

    @Test
    void rollupMatchesWalkingUpFromEveryCategory() {
        Random random = new Random(5);
        List<Category> rows = new ArrayList<>();
        for (int i = 0; i < 20_000; i++) {
            String parent = i == 0 ? null : "c" + random.nextInt(i);
            rows.add(new Category("c" + i, parent, random.nextInt(100)));
        }
        CategoryTree tree = new CategoryTree(rows);
        // The slow way: add each category's own count to itself and to every ancestor.
        Map<String, Category> byId = new HashMap<>();
        rows.forEach(c -> byId.put(c.id(), c));
        Map<String, Integer> expected = new HashMap<>();
        for (Category c : rows) {
            for (String at = c.id(); at != null; at = byId.get(at).parentId()) {
                expected.merge(at, c.productCount(), Integer::sum);
            }
        }
        assertThat(tree.productCountsWithSubcategories()).isEqualTo(expected);
        // Every category's subtree holds exactly the categories whose breadcrumb passes through it.
        String probe = "c" + random.nextInt(100);
        List<String> through = rows.stream().map(Category::id).filter(id -> tree.breadcrumb(id).contains(probe)).toList();
        assertThat(tree.subtree(probe)).containsExactlyInAnyOrderElementsOf(through);
    }
}
