package dev.commercepath.ai.langchain4j;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.ShoppingRequest;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import org.junit.jupiter.api.Test;

/** What the implementation LangChain4j generates for RequestExtractor sends, and what it hands back. */
class RequestExtractorTest {

    // region extractor-test
    @Test
    void fillsTheTemplatesAndAddsFormatInstructionsToTheUserMessage() {
        ScriptedLc4jModel model = new ScriptedLc4jModel().answers("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":"2026-12-25"}""");
        RequestExtractor extractor = AiServices.create(RequestExtractor.class, model);

        Result<ShoppingRequest> result = extractor.extract(
                "Running shoes under ₹4,000, size 9, by Friday", "2026-12-24", "Thu 2026-12-24, Fri 2026-12-25");

        assertThat(model.lastSystemText()).contains("Today is 2026-12-24. The next seven days are: Thu 2026-12-24");
        assertThat(model.lastUserText()).isEqualTo("""
                Running shoes under ₹4,000, size 9, by Friday
                You must answer strictly in the following JSON format: {
                "category": (type: string),
                "maxPriceRupees": (type: integer),
                "size": (type: string),
                "neededBy": (type: date string (2023-12-31))
                }""");
        assertThat(model.requests.getLast().responseFormat()).isNull(); // no JSON schema went to the model
        assertThat(result.finishReason()).isEqualTo(FinishReason.STOP);
        assertThat(result.tokenUsage().totalTokenCount()).isEqualTo(960);
        assertThat(result.content().maxPriceRupees()).isEqualTo(4000);
    }
    // endregion extractor-test
}
