package dev.commercepath.ai.langchain4j;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.commercepath.ai.shop.ShoppingRequest;
import dev.langchain4j.model.output.FinishReason;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class Lc4jRequestReaderTest {

    static final Clock NOON_IN_INDIA = Clock.fixed(Instant.parse("2026-12-24T06:30:00Z"), ZoneId.of("Asia/Kolkata"));
    static final String SHOES = "Running shoes under ₹4,000, size 9, by Friday";

    // region reader-test
    @Test
    void turnsTheRequestIntoCheckedFilters() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":"2026-12-25"}""");

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read(SHOES)).isEqualTo(new Understood(
                new ShoppingRequest("running shoes", 4000, "9", LocalDate.parse("2026-12-25"))));

        assertThat(model.lastSystemText()).contains("Today is 2026-12-24", "Fri 2026-12-25");
        assertThat(model.lastUserText()).startsWith(SHOES).contains("neededBy");
    }
    // endregion reader-test

    // region checks-test
    @Test
    void anAnswerCutOffMidwayIsRejected() {
        ScriptedLc4jModel model = new ScriptedLc4jModel()
                .answers("{\"category\":\"running shoes\",\"maxPri", FinishReason.LENGTH);

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("the answer was not the JSON that was asked for"));
    }

    @Test
    void completeLookingJsonFromAnUnfinishedAnswerIsStillRejected() {
        ScriptedLc4jModel model = new ScriptedLc4jModel()
                .answers("{\"category\":\"running shoes\"}", FinishReason.LENGTH);

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("the model did not finish: LENGTH"));
    }

    @Test
    void proseInsteadOfJsonIsRejected() {
        ScriptedLc4jModel model = new ScriptedLc4jModel()
                .answers("Sure! You want running shoes under 4000 rupees in size 9.");

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("the answer was not the JSON that was asked for"));
    }

    @Test
    void wellFormedJsonWithImpossibleValuesIsRejected() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("""
                {"category":"running shoes","maxPriceRupees":-4000,"size":"9","neededBy":"2026-12-20"}""");

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("a budget must be more than zero; the delivery date 2026-12-20 has passed"));
    }
    // endregion checks-test
}
