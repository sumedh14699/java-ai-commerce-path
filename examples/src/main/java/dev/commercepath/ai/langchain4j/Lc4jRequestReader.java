package dev.commercepath.ai.langchain4j;

import dev.commercepath.ai.shop.Calendar;
import dev.commercepath.ai.shop.Reading;
import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.commercepath.ai.shop.ShoppingRequest;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.output.OutputParsingException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** The same job as the Spring AI RequestReader, with a LangChain4j AI service. */
public final class Lc4jRequestReader {

    private final RequestExtractor extractor;
    private final Clock clock;

    // region read
    public Lc4jRequestReader(ChatModel model, Clock clock) {
        this.extractor = AiServices.create(RequestExtractor.class, model);
        this.clock = clock;
    }

    public Reading read(String customerText) {
        LocalDate today = LocalDate.now(clock);
        Result<ShoppingRequest> result;
        try {
            result = extractor.extract(customerText, today.toString(), Calendar.nextSevenDays(today));
        } catch (OutputParsingException notJson) {    // a cut-off answer also ends up here
            return new NotUnderstood("the answer was not the JSON that was asked for");
        }
        if (result.finishReason() != FinishReason.STOP) {
            return new NotUnderstood("the model did not finish: " + result.finishReason());
        }
        List<String> problems = result.content().problems(today);
        return problems.isEmpty()
                ? new Understood(result.content())
                : new NotUnderstood(String.join("; ", problems));
    }
    // endregion read
}
