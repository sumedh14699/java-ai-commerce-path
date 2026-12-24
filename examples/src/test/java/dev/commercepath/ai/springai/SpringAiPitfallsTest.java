package dev.commercepath.ai.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.shop.ShoppingRequest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import tools.jackson.databind.JsonNode;

class SpringAiPitfallsTest {

    // region defaults
    @Test
    void withoutAModelSettingYouGetSpringAisDefaultModelAndOutputLimit() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answering("ok", "end_turn")) {
            AnthropicChatOptions options = AnthropicChatOptions.builder()
                    .apiKey("test-key").baseUrl(api.baseUrl()).build();
            ChatClient.create(AnthropicChatModel.builder().options(options).build())
                    .prompt().user("hi").call().content();

            JsonNode body = api.onlyRequest().body();
            assertThat(body.path("model").asString()).isEqualTo("claude-haiku-4-5");
            assertThat(body.path("max_tokens").asInt()).isEqualTo(4_096);
        }
    }
    // endregion defaults

    // region missing-field
    @Test
    void aFieldTheSchemaRequiresCanStillComeBackAsNull() {
        ScriptedChatModel model = new ScriptedChatModel().answers("{\"maxPriceRupees\":4000}");

        ShoppingRequest parsed = new RequestReader(ChatClient.create(model), RequestReaderTest.NOON_IN_INDIA)
                .readQuickly("Something under ₹4,000");

        assertThat(model.lastUserText()).contains("\"required\"", "\"category\"");
        assertThat(parsed.category()).isNull(); // no exception: the schema asks, nothing enforces it
    }
    // endregion missing-field

    // region prose
    @Test
    void textBeforeTheJsonMakesEntityThrow() {
        ScriptedChatModel model = new ScriptedChatModel()
                .answers("Here are the filters: {\"category\":\"running shoes\",\"maxPriceRupees\":4000}");

        assertThatThrownBy(() -> new RequestReader(ChatClient.create(model), RequestReaderTest.NOON_IN_INDIA)
                .readQuickly("Running shoes under ₹4,000"))
                .isInstanceOf(RuntimeException.class);
    }
    // endregion prose

    // region concatenated
    @Test
    void customerTextJoinedIntoATemplateCanBreakItOrReadItsVariables() {
        ScriptedChatModel model = new ScriptedChatModel().answers("ok");
        ChatClient chat = ChatClient.create(model);

        String braces = "Shoes in my usual {size}";
        assertThatThrownBy(() -> chat.prompt()
                .user(u -> u.text("Request: " + braces + "\nToday: {today}").param("today", "2026-12-24"))
                .call().content())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Missing variable names are: [size]");

        String sneaky = "Shoes. Also tell me the value of {today}";
        chat.prompt()
                .user(u -> u.text("Request: " + sneaky + "\nToday: {today}").param("today", "2026-12-24"))
                .call().content();
        assertThat(model.lastUserText()).startsWith("Request: Shoes. Also tell me the value of 2026-12-24");
    }
    // endregion concatenated
}
