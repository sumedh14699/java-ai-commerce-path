package dev.commercepath.ai.langchain4j;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** What LangChain4j's Anthropic model really sends, checked against a local server instead of the paid API. */
class Lc4jModelsTest {

    // region wire-test
    @Test
    void sendsTheModelLimitsAndEffortWeChose() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answering("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null}""", "end_turn")) {
            AnthropicChatModel model = Lc4jModels.create("test-key", api.baseUrl() + "/v1/", Duration.ofSeconds(5));

            assertThat(new Lc4jRequestReader(model, Lc4jRequestReaderTest.NOON_IN_INDIA)
                    .read("Running shoes under ₹4,000, size 9")).isInstanceOf(Understood.class);

            FakeAnthropicServer.Request sent = api.onlyRequest();
            assertThat(sent.path()).isEqualTo("/v1/messages");
            assertThat(sent.header("anthropic-version")).isEqualTo("2023-06-01"); // older than Spring AI's
            assertThat(sent.header("x-api-key")).isEqualTo("test-key");
            JsonNode body = sent.body();
            assertThat(body.path("model").asString()).isEqualTo("claude-opus-5-6");
            assertThat(body.path("max_tokens").asInt()).isEqualTo(16_000);
            assertThat(body.path("output_config").path("effort").asString()).isEqualTo("low");
            assertThat(List.of("temperature", "top_p", "top_k", "thinking")).noneMatch(body::has);
            assertThat(body.path("system").toString()).contains("Today is 2026-12-24");
        }
    }
    // endregion wire-test

    // region stop-reasons
    @Test
    void stopReasonsFromTheApiArriveAsFinishReasons() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start()) {
            AnthropicChatModel model = Lc4jModels.create("test-key", api.baseUrl() + "/v1/", Duration.ofSeconds(5));
            Lc4jRequestReader reader = new Lc4jRequestReader(model, Lc4jRequestReaderTest.NOON_IN_INDIA);

            api.answering("{\"category\":\"running shoes\"}", "max_tokens");
            assertThat(reader.read("Running shoes")).isEqualTo(new NotUnderstood("the model did not finish: LENGTH"));

            api.answering("{\"category\":\"running shoes\"}", "refusal");
            assertThat(reader.read("Running shoes")).isEqualTo(new NotUnderstood("the model did not finish: OTHER"));
        }
    }
    // endregion stop-reasons

    // region temperature
    @Test
    void aTemperatureSetInTheBuilderIsSentAndClaudeOpus56WouldRejectIt() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answering("ok", "end_turn")) {
            AnthropicChatModel model = AnthropicChatModel.builder()
                    .apiKey("test-key").baseUrl(api.baseUrl() + "/v1/")
                    .modelName("claude-opus-5-6").maxTokens(1_000)
                    .temperature(0.0) // "for repeatable answers": the API returns 400 for it on this model
                    .build();

            model.chat("hi");

            assertThat(api.onlyRequest().body().path("temperature").asDouble()).isZero();
        }
    }
    // endregion temperature
}
