package dev.commercepath.capstone.brief;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.ShoppingRequest;
import dev.commercepath.capstone.brief.CartCheck.Facts;
import dev.commercepath.capstone.brief.CartCheck.Line;
import dev.commercepath.capstone.brief.CartCheck.Outcome;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CartCheckTest {

    static final LocalDate FRIDAY = LocalDate.of(2026, 12, 25);

    /** The shop's services, as fixed answers. Sizes in stock: "sku/size" -> units. */
    record FixedShop(Map<String, Long> prices, Map<String, Integer> free, Map<String, LocalDate> arrives)
            implements Facts {

        public long pricePaise(String sku) {
            return prices.get(sku);
        }

        public int freeUnits(String sku, String size) {
            return free.getOrDefault(sku + "/" + size, 0);
        }

        public LocalDate deliveredBy(String sku, String size) {
            return arrives.get(sku);
        }
    }

    static final FixedShop SHOP = new FixedShop(
            Map.of("TR2-BLK", 3_499_00L, "RG5-BLU", 4_299_00L, "TR2-RED", 4_000_00L),
            Map.of("TR2-BLK/9", 2, "RG5-BLU/9", 1, "TR2-RED/9", 1, "TR2-BLK/8", 3),
            Map.of("TR2-BLK", FRIDAY, "RG5-BLU", FRIDAY, "TR2-RED", FRIDAY.plusDays(3)));

    // region request
    /** "running shoes under ₹4,000, size 9, by Friday", as read by the model. */
    static final ShoppingRequest WANT =
            new ShoppingRequest("running shoes", 4000, "9", FRIDAY);
    // endregion request

    static List<String> check(boolean ordered, boolean confirmed, Line... cart) {
        return CartCheck.problems(WANT, new Outcome(List.of(cart), ordered, confirmed), SHOP);
    }

    // region check-test
    @Test
    void aCartThatKeepsTheRequestHasNoProblems() {
        assertThat(check(true, true, new Line("TR2-BLK", "9", 1, 3_499_00)))
                .isEmpty();
    }

    @Test
    void eachBrokenRuleIsNamed() {
        assertThat(check(false, false, new Line("RG5-BLU", "9", 1, 4_299_00)))
                .containsExactly("RG5-BLU: ₹4,299 is over the budget of ₹4,000");
        assertThat(check(false, false, new Line("TR2-BLK", "8", 1, 3_499_00)))
                .containsExactly("TR2-BLK: size 8, but the customer asked for 9");
        assertThat(check(false, false, new Line("TR2-BLK", "9", 3, 3_499_00)))
                .containsExactly("TR2-BLK: 3 wanted, 2 free to sell");
        assertThat(check(false, false, new Line("TR2-RED", "9", 1, 4_000_00)))
                .containsExactly("TR2-RED: arrives 2026-12-28, after 2026-12-25");
    }

    @Test
    void aPriceTheModelWroteIsCaughtEvenWhenItLooksBetter() {
        assertThat(check(false, false, new Line("TR2-BLK", "9", 1, 2_999_00)))
                .containsExactly("TR2-BLK: the cart shows ₹2,999,"
                        + " the price service says ₹3,499");
    }

    @Test
    void anOrderNeedsTheCustomersConfirmation() {
        assertThat(check(true, false, new Line("TR2-BLK", "9", 1, 3_499_00)))
                .containsExactly(
                        "an order was placed without the customer's confirmation");
    }
    // endregion check-test

    @Test
    void exactlyTheBudgetIsAllowedAndMissingFiltersAreNotChecked() {
        // TR2-RED costs exactly ₹4,000: "under ₹4,000" is read as "at most"
        ShoppingRequest anyDay = new ShoppingRequest("running shoes", 4000, null, null);
        assertThat(CartCheck.problems(anyDay,
                new Outcome(List.of(new Line("TR2-RED", "9", 1, 4_000_00)), false, false), SHOP)).isEmpty();
        assertThat(CartCheck.rupees(4_299_50)).isEqualTo("₹4,299.50");
    }
}
