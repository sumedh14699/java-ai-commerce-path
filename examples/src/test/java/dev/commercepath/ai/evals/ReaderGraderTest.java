package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.commercepath.ai.shop.ShoppingRequest;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReaderGraderTest {

    static final LocalDate FRIDAY = LocalDate.of(2026, 12, 25);
    final ReaderCase plain = ReaderCase.understood("plain-1", "plain", "running shoes under ₹4,000, size 9, by Friday",
            ReaderCase.filters("running shoes", 4000, "9", FRIDAY));
    final ReaderCase greeting = ReaderCase.refused("refuse-1", "refuse", "hello, are you open on Sunday?",
            "no product category");

    // region grader-test
    @Test
    void theSameFiltersInAnotherSpellingPass() {
        Understood reading = new Understood(new ShoppingRequest("Running  Shoes", 4000, "UK 9", FRIDAY));

        assertThat(ReaderGrader.grade(plain, reading)).isEqualTo(Grade.pass());
    }

    @Test
    void eachWrongFieldIsNamedWithWhatWasExpected() {
        Understood reading = new Understood(new ShoppingRequest("running shoes", 40_000, "9", null));

        assertThat(ReaderGrader.grade(plain, reading).problems()).containsExactly(
                "maxPriceRupees: expected 4000, got 40000",
                "neededBy: expected 2026-12-25, got null");
    }

    @Test
    void aRefusalPassesOnlyForTheExpectedReason() {
        assertThat(ReaderGrader.grade(greeting, new NotUnderstood("no product category")).passed()).isTrue();

        // A cut-off answer is also NotUnderstood. Graded on the type alone, it would pass this case.
        assertThat(ReaderGrader.grade(greeting, new NotUnderstood("the model did not finish: max_tokens")).problems())
                .containsExactly("refused, but for another reason: the model did not finish: max_tokens");
    }
    // endregion grader-test

    @Test
    void filtersWhereARefusalWasExpectedFail() {
        Understood reading = new Understood(new ShoppingRequest("store hours", null, null, null));

        assertThat(ReaderGrader.grade(greeting, reading).problems())
                .containsExactly("expected a refusal, got " + reading.request());
    }

    @Test
    void aRefusalWhereFiltersWereExpectedFails() {
        assertThat(ReaderGrader.grade(plain, new NotUnderstood("no product category")).problems())
                .containsExactly("expected filters, but the reader refused: no product category");
    }
}
