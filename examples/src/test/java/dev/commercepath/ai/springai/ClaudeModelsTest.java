package dev.commercepath.ai.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.shop.Reading.NotUnderstood;
import dev.commercepath.ai.shop.Reading.Understood;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import tools.jackson.databind.JsonNode;

/** What Spring AI's Anthropic model really sends, checked against a local server instead of the paid API. */
class ClaudeModelsTest {

    // region wire-test
    @Test
    void sendsTheModelAndLimitsWeChoseAndNoSamplingParameters() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answering("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null}""", "end_turn")) {
            ChatModel model = ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5));
            RequestReader reader = new RequestReader(ChatClient.create(model), RequestReaderTest.NOON_IN_INDIA);

            assertThat(reader.read("Running shoes under ₹4,000, size 9")).isInstanceOf(Understood.class);

            FakeAnthropicServer.Request sent = api.onlyRequest();
            assertThat(sent.path()).isEqualTo("/v1/messages");
            assertThat(sent.header("anthropic-version")).isEqualTo("2026-10-21");
            assertThat(sent.header("authorization")).isEqualTo("Bearer test-key");
            JsonNode body = sent.body();
            assertThat(body.path("model").asString()).isEqualTo("claude-opus-5-6");
            assertThat(body.path("max_tokens").asInt()).isEqualTo(16_000);
            assertThat(body.path("output_config").path("effort").asString()).isEqualTo("low");
            assertThat(List.of("temperature", "top_p", "top_k", "thinking")).noneMatch(body::has);
            assertThat(body.path("system").asString()).contains("Today is 2026-12-24");
        }
    }
    // endregion wire-test

    // region thinking-test
    @Test
    void aThinkingBlockBeforeTheAnswerIsSkipped() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answeringAfterThinking("""
                {"category":"running shoes","maxPriceRupees":4000,"size":"9","neededBy":null}""", "end_turn")) {
            RequestReader reader = new RequestReader(
                    ChatClient.create(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5))),
                    RequestReaderTest.NOON_IN_INDIA);

            assertThat(reader.read("Running shoes under ₹4,000, size 9")).isInstanceOf(Understood.class);
        }
    }

    @Test
    void thinkingThatUsesTheWholeLimitLeavesNoTextAndIsRejected() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start().answeringAfterThinking(null, "max_tokens")) {
            RequestReader reader = new RequestReader(
                    ChatClient.create(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5))),
                    RequestReaderTest.NOON_IN_INDIA);

            assertThat(reader.read("Running shoes")).isEqualTo(new NotUnderstood("the model did not finish: max_tokens"));
        }
    }
    // endregion thinking-test

    /** Claude Opus 5.6 can stop a schema-bound answer with this reason, as an HTTP 200 with cut-off JSON. */
    @Test
    void anAnswerStoppedForNotMatchingTheSchemaIsRejected() {
        try (FakeAnthropicServer api = FakeAnthropicServer.start()
                .answering("{\"category\":\"running sh", "schema_enforcement_failed")) {
            RequestReader reader = new RequestReader(
                    ChatClient.create(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5))),
                    RequestReaderTest.NOON_IN_INDIA);

            assertThat(reader.read("Running shoes"))
                    .isEqualTo(new NotUnderstood("the model did not finish: schema_enforcement_failed"));
        }
    }

    // region timeout-test
    @Test
    void anApiThatNeverAnswersFailsAfterTheTimeoutAndOneRetry() throws IOException {
        try (ServerSocket silent = new ServerSocket(0)) {
            List<Socket> held = acceptForever(silent);
            ChatModel model = ClaudeModels.create("test-key", "http://127.0.0.1:" + silent.getLocalPort(),
                    Duration.ofSeconds(1));

            long start = System.nanoTime();
            assertThatThrownBy(() -> ChatClient.create(model).prompt().user("hi").call().content())
                    .isInstanceOf(RuntimeException.class);
            Duration waited = Duration.ofNanos(System.nanoTime() - start);

            assertThat(held).hasSize(2);                       // the first try and one retry
            assertThat(waited).isBetween(Duration.ofMillis(1_900), Duration.ofSeconds(8));
        }
    }
    // endregion timeout-test

    @Test
    void refusesToStartWithoutAKey() {
        assertThatThrownBy(() -> ClaudeModels.create(" ", null, Duration.ofSeconds(5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Set ANTHROPIC_API_KEY to call the model");
    }

    /** Accepts connections and never writes a byte, like a service that is up but stuck. */
    static List<Socket> acceptForever(ServerSocket server) {
        List<Socket> held = new CopyOnWriteArrayList<>();
        Thread.ofVirtual().start(() -> {
            try {
                while (true) {
                    held.add(server.accept());
                }
            } catch (IOException closed) {
                // the test closed the server
            }
        });
        return held;
    }
}
