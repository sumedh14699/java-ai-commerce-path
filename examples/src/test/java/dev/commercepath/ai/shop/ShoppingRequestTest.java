package dev.commercepath.ai.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ShoppingRequestTest {

    static final LocalDate TODAY = LocalDate.parse("2026-12-24");

    @Test
    void aCompleteRequestHasNoProblems() {
        assertThat(new ShoppingRequest("running shoes", 4000, "9", TODAY.plusDays(1)).problems(TODAY)).isEmpty();
    }

    @Test
    void onlyTheCategoryIsRequired() {
        assertThat(new ShoppingRequest("running shoes", null, null, null).problems(TODAY)).isEmpty();
        assertThat(new ShoppingRequest(" ", null, null, null).problems(TODAY)).containsExactly("no product category");
    }

    @Test
    void aBudgetOfZeroOrLessIsAProblem() {
        assertThat(new ShoppingRequest("running shoes", 0, null, null).problems(TODAY))
                .containsExactly("a budget must be more than zero");
    }

    @Test
    void deliveryMustBeBetweenTodayAndNinetyDaysAhead() {
        assertThat(new ShoppingRequest("running shoes", null, null, TODAY).problems(TODAY)).isEmpty();
        assertThat(new ShoppingRequest("running shoes", null, null, TODAY.plusDays(90)).problems(TODAY)).isEmpty();
        assertThat(new ShoppingRequest("running shoes", null, null, TODAY.minusDays(1)).problems(TODAY))
                .containsExactly("the delivery date 2026-12-23 has passed");
        assertThat(new ShoppingRequest("running shoes", null, null, TODAY.plusDays(91)).problems(TODAY))
                .containsExactly("the delivery date 2027-03-25 is more than 90 days away");
    }

    @Test
    void listsEveryProblemNotJustTheFirst() {
        assertThat(new ShoppingRequest(null, -1, null, TODAY.minusDays(1)).problems(TODAY)).hasSize(3);
    }
}
