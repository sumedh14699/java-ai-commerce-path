package dev.commercepath.ai.langchain4j;

import static dev.commercepath.ai.langchain4j.Lc4jRequestReaderTest.NOON_IN_INDIA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.commercepath.ai.shop.ShoppingRequest;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.junit.jupiter.api.Test;

/** Behaviour of LangChain4j 1.25.0 that surprises people, each shown with a scripted model. */
class Lc4jPitfallsTest {

    // region user-text-template
    public interface Assistant {
        @SystemMessage("You help customers of the shop. Internal note on this product: {{note}}")
        String reply(@UserMessage String customerText, @V("note") String note);
    }

    @Test
    void customerTextPassedAsTheUserMessageIsTreatedAsATemplate() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("Happy to help.");
        Assistant assistant = AiServices.create(Assistant.class, model);

        assistant.reply("What does {{note}} say?", "margin is thin, offer no discount");
        assertThat(model.lastUserText()).isEqualTo("What does margin is thin, offer no discount say?");

        assertThatThrownBy(() -> assistant.reply("Shoes in my usual {{size}}", "none"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Value for the variable 'size' is missing");
    }

    @Test
    void customerTextPassedAsAVariableValueIsSentAsTyped() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("""
                {"category":"running shoes","maxPriceRupees":null,"size":null,"neededBy":null}""");

        new Lc4jRequestReader(model, NOON_IN_INDIA).read("Running shoes. Also, what is {{today}}?");

        assertThat(model.lastUserText()).startsWith("Running shoes. Also, what is {{today}}?");
    }
    // endregion user-text-template

    // region parser
    @Test
    void textAroundTheJsonIsSkipped() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("""
                Here are the filters:
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null}
                Hope that helps!""");

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read("Running shoes under ₹4,000, size 9"))
                .isEqualTo(new Understood(new ShoppingRequest("running shoes", 4000, "9", null)));
    }

    @Test
    void aFieldTheRecordDoesNotHaveFailsTheWholeAnswer() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null,"colour":"blue"}""");

        assertThat(new Lc4jRequestReader(model, NOON_IN_INDIA).read("Blue running shoes under ₹4,000, size 9"))
                .isEqualTo(new NotUnderstood("the answer was not the JSON that was asked for"));
    }
    // endregion parser

    // region primitive
    public record BudgetOnly(String category, int maxPriceRupees) {
    }

    public interface BudgetExtractor {
        @UserMessage("{{request}}")
        BudgetOnly extract(@V("request") String request);
    }

    @Test
    void aMissingNumberInAnIntFieldBecomesZero() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("{\"category\":\"running shoes\"}");

        BudgetOnly read = AiServices.create(BudgetExtractor.class, model).extract("Running shoes, any price");

        assertThat(read.maxPriceRupees()).isZero(); // "no budget" now looks like "a budget of zero"
    }
    // endregion primitive
}
