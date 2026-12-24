package dev.commercepath.ai.basics;

import static dev.commercepath.ai.basics.TestTexts.ofTokens;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.basics.ContextBudget.Turn;
import java.util.List;
import org.junit.jupiter.api.Test;

class ContextBudgetTest {

    // region fit-test
    private final ContextBudget budget = new ContextBudget(1_000);
    private final String system = ofTokens(200);
    private final String question = ofTokens(100); // 700 tokens left for history

    @Test
    void keepsTheNewestTurnsThatFitAndDropsTheOldest() {
        Turn oldest = new Turn(ofTokens(150), ofTokens(150));
        Turn middle = new Turn(ofTokens(150), ofTokens(150));
        Turn newest = new Turn(ofTokens(150), ofTokens(150));

        assertThat(budget.fit(system, List.of(oldest, middle, newest), question))
                .containsExactly(middle, newest);
    }

    @Test
    void stopsAtTheFirstTurnThatDoesNotFitRatherThanSkippingIt() {
        Turn small = new Turn(ofTokens(50), ofTokens(50));
        Turn huge = new Turn(ofTokens(400), ofTokens(400)); // say, a pasted order history
        Turn last = new Turn(ofTokens(50), ofTokens(50));

        // The oldest turn would fit, but keeping it behind the missing one would mislead the model.
        assertThat(budget.fit(system, List.of(small, huge, last), question)).containsExactly(last);
    }

    @Test
    void refusesWhenTheNewMessageAloneIsTooLong() {
        assertThatThrownBy(() -> budget.fit(system, List.of(), ofTokens(900)))
                .isInstanceOf(IllegalArgumentException.class);
    }
    // endregion fit-test

    @Test
    void estimatesTwoAndAHalfCharactersPerToken() {
        assertThat(TokenEstimate.of("x".repeat(2_500_000))).isEqualTo(1_000_000);
        assertThat(TokenEstimate.of("")).isZero();
    }
}
