package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.basics.ModelPrice;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.evals.EvalRun.Status;
import dev.commercepath.ai.springai.ClaudeModels;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatModel;

/** The live eval's code, run against the local fake server: no key, no cost. */
class LiveReaderEvalTest {

    final FakeAnthropicServer api = FakeAnthropicServer.start();
    final ByteArrayOutputStream printed = new ByteArrayOutputStream();

    @AfterEach
    void stop() {
        api.close();
    }

    AnthropicChatModel model() {
        return ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5));
    }

    // region live-test
    @Test
    void theRunSaysWhatItWillSpendAndReportsEachCase() {
        api.answering(ScriptedAnswers.perfect(ReaderEvalSet.CASES.getFirst()), "end_turn");   // right for plain-1 only

        Report report = LiveReaderEval.run(model(), ModelPrice.OPUS_5_6, new BigDecimal("1.00"), 1,
                new PrintStream(printed, true, StandardCharsets.UTF_8));

        assertThat(printed.toString(StandardCharsets.UTF_8)).startsWith(
                "Up to 13 calls to claude-opus-5-6. The run stops when it has spent $1.00.");
        assertThat(api.requests()).hasSize(13);
        assertThat(report.find("plain-1").orElseThrow().status()).isEqualTo(Status.PASSED);
        assertThat(report.find("refuse-1").orElseThrow().problems().getFirst()).startsWith("expected a refusal");
        assertThat(report.spentUsd()).isEqualByComparingTo("0.0624");              // 13 calls at $0.0048
    }

    @Test
    void anotherModelKeepsTheLessonsSettings() {
        api.answering("ok", "end_turn");

        LiveReaderEval.withModel(model(), "claude-haiku-5-5").call("hi");

        FakeAnthropicServer.Request sent = api.onlyRequest();
        assertThat(sent.body().path("model").asString()).isEqualTo("claude-haiku-5-5");
        assertThat(sent.body().path("max_tokens").asInt()).isEqualTo(16_000);
        assertThat(sent.header("authorization")).isEqualTo("Bearer test-key");
    }
    // endregion live-test

    @Test
    void eachModelTheRunCanPriceIsListed() {
        assertThat(LiveReaderEval.PRICES).containsOnlyKeys("claude-opus-5-6", "claude-sonnet-5-6", "claude-haiku-5-5");
    }
}
