package dev.commercepath.ai.langchain4j;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.Capability;
import java.time.Duration;
import java.util.List;
import java.util.Map;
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
            assertThat(body.path("output_config").has("format")).isFalse(); // no JSON schema by default
            assertThat(body.path("messages").get(0).toString())
                    .contains("You must answer strictly in the following JSON format");
        }
    }
    // endregion wire-test

    // region thinking-test
    @Test
    void aThinkingBlockBeforeTheAnswerIsSkipped() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answeringAfterThinking("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null}""", "end_turn")) {
            Lc4jRequestReader reader = new Lc4jRequestReader(
                    Lc4jModels.create("test-key", api.baseUrl() + "/v1/", Duration.ofSeconds(5)),
                    Lc4jRequestReaderTest.NOON_IN_INDIA);

            assertThat(reader.read("Running shoes under ₹4,000, size 9")).isInstanceOf(Understood.class);
        }
    }

    @Test
    void thinkingThatUsesTheWholeLimitLooksLikeBadJson() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answeringAfterThinking(null, "max_tokens")) {
            Lc4jRequestReader reader = new Lc4jRequestReader(
                    Lc4jModels.create("test-key", api.baseUrl() + "/v1/", Duration.ofSeconds(5)),
                    Lc4jRequestReaderTest.NOON_IN_INDIA);

            // Rejected, but the parsing error comes first, so the reason does not say it was cut off.
            assertThat(reader.read("Running shoes"))
                    .isEqualTo(new NotUnderstood("the answer was not the JSON that was asked for"));
        }
    }
    // endregion thinking-test

    // region schema-and-effort
    @Test
    void switchingOnJsonSchemaNextToACustomEffortSendsOutputConfigTwice() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answering("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null}""", "end_turn")) {
            AnthropicChatModel model = AnthropicChatModel.builder()
                    .apiKey("test-key").baseUrl(api.baseUrl() + "/v1/")
                    .modelName("claude-opus-5-6").maxTokens(16_000)
                    .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA) // the schema goes to Claude
                    .customParameters(Map.of("output_config", Map.of("effort", "low")))
                    .build();

            new Lc4jRequestReader(model, Lc4jRequestReaderTest.NOON_IN_INDIA).read("Running shoes, size 9");

            String sent = api.onlyRequest().rawBody();
            assertThat(sent).contains("\"json_schema\"").doesNotContain("You must answer strictly");
            assertThat(sent.split("\"output_config\"", -1)).hasSize(3); // the same key, twice in one object
        }
    }
    // endregion schema-and-effort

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

            // Claude Opus 5.6 can stop a schema-bound answer with this reason,
            // as an HTTP 200. Cut-off JSON fails to parse; JSON that parses
            // still arrives as OTHER, not STOP.
            String failed = "schema_enforcement_failed";
            api.answering("{\"category\":\"running sh", failed);
            var cutOff = reader.read("Running shoes");
            assertThat(cutOff).isEqualTo(new NotUnderstood(
                    "the answer was not the JSON that was asked for"));
            api.answering("{\"maxPriceRupees\":4000}", failed);
            assertThat(reader.read("Running shoes")).isEqualTo(
                    new NotUnderstood("the model did not finish: OTHER"));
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
            assertThat(api.ruleProblems())   // the fake server applies the real API's rule
                    .containsExactly("temperature is sent; Claude Opus 5.6 rejects sampling parameters");
        }
    }
    // endregion temperature
}
