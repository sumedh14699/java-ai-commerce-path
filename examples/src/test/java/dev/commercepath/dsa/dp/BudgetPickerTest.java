package dev.commercepath.dsa.dp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.dp.BudgetPicker.Item;
import dev.commercepath.dsa.dp.BudgetPicker.Pick;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BudgetPickerTest {

    // region usage
    @Test
    void picksTheMostWantedItemsThatFitTheCard() {
        List<Item> wishlist = List.of(
            new Item("HEADPHONES", 1_499, 8),
            new Item("BOOK", 399, 4),
            new Item("BACKPACK", 1_199, 6),
            new Item("BOTTLE", 449, 4),
            new Item("CHARGER", 799, 5));
        Pick pick = BudgetPicker.best(wishlist, 2_000);
        // The headphones with the bottle score 12. The book, bottle and charger score 13, and cost less.
        assertThat(pick.items()).extracting(Item::sku).containsExactly("BOOK", "BOTTLE", "CHARGER");
        assertThat(pick.priority()).isEqualTo(13);
        assertThat(pick.spentRupees()).isEqualTo(1_647);
    }
    // endregion usage

    @Test
    void handlesEmptyListsZeroBudgetsFreeItemsAndLimits() {
        assertThat(BudgetPicker.best(List.of(), 500)).isEqualTo(new Pick(List.of(), 0, 0));
        assertThat(BudgetPicker.best(List.of(new Item("A", 10, 5)), 0).items()).isEmpty();
        assertThat(BudgetPicker.best(List.of(new Item("FREE", 0, 2)), 0).items()).extracting(Item::sku).containsExactly("FREE");
        assertThat(BudgetPicker.best(List.of(new Item("A", 600, 9)), 500).items()).isEmpty();
        assertThat(BudgetPicker.best(List.of(new Item("A", 100, 3), new Item("A", 100, 3)), 200).priority()).isEqualTo(6);
        assertThatIllegalArgumentException().isThrownBy(() -> new Item("X", -1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> BudgetPicker.best(List.of(), -1));
        List<Item> lots = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            lots.add(new Item("SKU-" + i, 100 + i, 1));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> BudgetPicker.best(lots, 50_000));   // 201 x 50,001 cells
        assertThatIllegalArgumentException()
                .isThrownBy(() -> BudgetPicker.best(List.of(new Item("A", 10, 1)), Integer.MAX_VALUE));   // budget + 1 overflows an int
        assertThatIllegalArgumentException().isThrownBy(() -> BudgetPicker.best(List.of(), 2_000_000_000));   // the one row alone is too big
    }

    @Test
    void agreesWithTryingEverySetOfItems() {
        Random random = new Random(199);
        for (int round = 0; round < 300; round++) {
            List<Item> wishlist = new ArrayList<>();
            int n = random.nextInt(12);
            for (int i = 0; i < n; i++) {
                wishlist.add(new Item("S" + i, random.nextInt(60), random.nextInt(20)));
            }
            int budget = random.nextInt(150);
            Pick pick = BudgetPicker.best(wishlist, budget);
            int best = 0;
            for (int mask = 0; mask < 1 << n; mask++) {
                int spent = 0;
                int priority = 0;
                for (int i = 0; i < n; i++) {
                    if ((mask & 1 << i) != 0) {
                        spent += wishlist.get(i).priceRupees();
                        priority += wishlist.get(i).priority();
                    }
                }
                if (spent <= budget) {
                    best = Math.max(best, priority);
                }
            }
            assertThat(pick.priority()).isEqualTo(best);
            assertThat(pick.spentRupees()).isLessThanOrEqualTo(budget);
            assertThat(pick.items().stream().mapToInt(Item::priority).sum()).isEqualTo(best);
            assertThat(pick.items().stream().mapToInt(Item::priceRupees).sum()).isEqualTo(pick.spentRupees());
        }
    }

    @Test
    void handlesTheLargestTableItAllows() {
        Random random = new Random(211);
        List<Item> wishlist = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            wishlist.add(new Item("SKU-" + i, 50 + random.nextInt(2_000), 1 + random.nextInt(10)));
        }
        Pick pick = BudgetPicker.best(wishlist, 49_999);                // 200 x 50,000 cells: exactly the limit
        assertThat(pick.spentRupees()).isLessThanOrEqualTo(49_999);
        int[] w = wishlist.stream().mapToInt(Item::priceRupees).toArray();
        int[] v = wishlist.stream().mapToInt(Item::priority).toArray();
        assertThat(pick.priority()).isEqualTo(GridDp.knapsackOneRow(w, v, 49_999));
    }
}
