package dev.commercepath.ai.springai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.commercepath.ai.shop.ShoppingRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class RequestReaderTest {

    static final Clock NOON_IN_INDIA = Clock.fixed(Instant.parse("2026-12-24T06:30:00Z"), ZoneId.of("Asia/Kolkata"));
    static final String SHOES = "Running shoes under ₹4,000, size 9, by Friday";

    // region reader-test
    @Test
    void turnsTheRequestIntoCheckedFilters() {
        ScriptedChatModel model = new ScriptedChatModel().answers("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":"2026-12-25"}""");
        RequestReader reader = new RequestReader(ChatClient.create(model), NOON_IN_INDIA);

        assertThat(reader.read(SHOES)).isEqualTo(new Understood(
                new ShoppingRequest("running shoes", 4000, "9", LocalDate.parse("2026-12-25"))));

        // What the model was sent: the rules with today's dates, then the request and the JSON schema.
        assertThat(model.lastSystemText()).contains("Today is 2026-12-24", "Fri 2026-12-25");
        assertThat(model.lastUserText()).startsWith(SHOES).contains("JSON Schema", "\"neededBy\"");
    }
    // endregion reader-test

    // region checks-test
    @Test
    void anAnswerCutOffAtMaxTokensIsRejectedBeforeItIsParsed() {
        ScriptedChatModel model = new ScriptedChatModel()
                .answers("{\"category\":\"running shoes\",\"maxPri", "max_tokens", 900, 16_000);

        assertThat(new RequestReader(ChatClient.create(model), NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("the model did not finish: max_tokens"));
    }

    @Test
    void proseInsteadOfJsonIsRejected() {
        ScriptedChatModel model = new ScriptedChatModel()
                .answers("Sure! You want running shoes under 4000 rupees in size 9.");

        assertThat(new RequestReader(ChatClient.create(model), NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("the answer was not the JSON that was asked for"));
    }

    @Test
    void wellFormedJsonWithImpossibleValuesIsRejected() {
        ScriptedChatModel model = new ScriptedChatModel().answers("""
                {"category":"running shoes","maxPriceRupees":-4000,"size":"9","neededBy":"2026-12-20"}""");

        assertThat(new RequestReader(ChatClient.create(model), NOON_IN_INDIA).read(SHOES))
                .isEqualTo(new NotUnderstood("a budget must be more than zero; the delivery date 2026-12-20 has passed"));
    }
    // endregion checks-test
}
