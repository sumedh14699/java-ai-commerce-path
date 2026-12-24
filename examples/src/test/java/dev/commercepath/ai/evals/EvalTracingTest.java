package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.basics.ModelPrice;
import dev.commercepath.ai.evals.EvalRun.CaseResult;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.evals.EvalRun.Status;
import dev.commercepath.ai.springai.ClaudeModels;
import dev.commercepath.ai.springai.RequestReader;
import dev.commercepath.observability.Telemetry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.observation.ChatModelMeterObservationHandler;

class EvalTracingTest {

    final InMemorySpanExporter spans = InMemorySpanExporter.create();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final Telemetry telemetry = Telemetry.create(spans, meters);
    final FakeAnthropicServer api = FakeAnthropicServer.start();
    final EvalBudget budget = new EvalBudget(new BigDecimal("1.00"), ModelPrice.OPUS_5_6);

    @AfterEach
    void stop() {
        api.close();
        telemetry.close();
    }

    // region wiring
    ChatClient observedClient() {
        // The token counter. Spring AI's auto-configuration adds it when there is a MeterRegistry; by hand, you do.
        telemetry.observations.observationConfig().observationHandler(new ChatModelMeterObservationHandler(meters));
        AnthropicChatModel model = AnthropicChatModel.builder()
                .options(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5)).getOptions())
                .observationRegistry(telemetry.observations)            // the model call's span
                .build();
        return ChatClient.builder(model, telemetry.observations, null, null)   // the chat client's span
                .defaultAdvisors(budget)
                .build();
    }
    // endregion wiring

    Report runFirstCases(int count) {
        RequestReader reader = new RequestReader(observedClient(), ReaderEvalSet.CLOCK);
        return new EvalRun("reader v1 on claude-opus-5-6", 1, budget, telemetry.observations, telemetry.tracer)
                .run(ReaderEvalSet.CASES.subList(0, count), c -> ReaderGrader.grade(c, reader.read(c.text())));
    }

    SpanData span(String name) {
        return spans.getFinishedSpanItems().stream().filter(s -> s.getName().equals(name)).findFirst().orElseThrow(
                () -> new AssertionError(name + " not in " + spans.getFinishedSpanItems().stream()
                        .map(SpanData::getName).toList()));
    }

    List<String> ancestors(SpanData span) {
        Map<String, SpanData> byId = spans.getFinishedSpanItems().stream()
                .collect(Collectors.toMap(SpanData::getSpanId, s -> s));
        List<String> names = new ArrayList<>();
        for (SpanData s = byId.get(span.getParentSpanId()); s != null; s = byId.get(s.getParentSpanId())) {
            names.add(s.getName());
        }
        return names;
    }

    // region trace-test
    @Test
    void aFailedCaseLeadsToItsTraceAndTheModelCallInsideIt() {
        api.answering("""
                {"category":"running shoes","maxPriceRupees":40000,"size":"9","neededBy":"2026-12-25"}""", "end_turn");

        CaseResult plain = runFirstCases(1).cases().getFirst();

        assertThat(plain.status()).isEqualTo(Status.FAILED);
        SpanData evalCase = span("eval.case");
        SpanData modelCall = span("chat claude-opus-5-6");
        assertThat(plain.traceId()).isEqualTo(evalCase.getTraceId()).isEqualTo(modelCall.getTraceId());
        assertThat(ancestors(modelCall)).endsWith("eval.case");
        assertThat(evalCase.getAttributes().get(AttributeKey.stringKey("eval.case.id"))).isEqualTo("plain-1");
        assertThat(modelCall.getAttributes().get(AttributeKey.stringKey("gen_ai.usage.input_tokens")))
                .isEqualTo("900");
        // By default no span holds the customer's words.
        assertThat(spans.getFinishedSpanItems()).allSatisfy(s ->
                assertThat(s.getAttributes().asMap().values().toString()).doesNotContain("under ₹4,000"));
    }
    // endregion trace-test

    // region tokens-test
    @Test
    void theTokenCounterHasInputOutputAndTotalSeries() {
        api.answering(ScriptedAnswers.perfect(ReaderEvalSet.CASES.getFirst()), "end_turn");

        runFirstCases(2);

        Map<String, Double> byType = meters.find("gen_ai.client.token.usage").counters().stream()
                .collect(Collectors.toMap(c -> c.getId().getTag("gen_ai.token.type"), Counter::count, Double::sum));
        assertThat(byType).containsExactlyInAnyOrderEntriesOf(Map.of("input", 1800.0, "output", 120.0, "total", 1920.0));
        // Summed over every series, the tokens count twice.
        assertThat(byType.values().stream().mapToDouble(Double::doubleValue).sum()).isEqualTo(3840.0);
    }
    // endregion tokens-test
}
