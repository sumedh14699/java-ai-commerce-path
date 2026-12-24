package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.basics.ModelPrice;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.evals.EvalRun.Status;
import dev.commercepath.ai.springai.RequestReader;
import dev.commercepath.ai.springai.ScriptedChatModel;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class EvalRunTest {

    record Stub(String id, String tag, boolean mustPass) implements EvalCase {
    }

    static final List<Stub> STUBS = List.of(new Stub("steady", "plain", false), new Stub("broken", "plain", false),
            new Stub("flaky", "dates", false), new Stub("timeout", "plain", false));

    static EvalRun run(int trials, EvalBudget budget) {
        return new EvalRun("stub", trials, budget, ObservationRegistry.NOOP, Tracer.NOOP);
    }

    static EvalBudget generous() {
        return new EvalBudget(new BigDecimal("1.00"), ModelPrice.OPUS_5_6);
    }

    // region run-test
    @Test
    void eachCaseRunsEveryTrialAndIsReportedOnItsOwn() {
        AtomicInteger flakyCalls = new AtomicInteger();
        Function<Stub, Grade> attempt = c -> switch (c.id()) {
            case "steady" -> Grade.pass();
            case "broken" -> Grade.fail("size: expected 9, got 19");
            case "flaky" -> flakyCalls.incrementAndGet() % 2 == 1 ? Grade.pass()
                    : Grade.fail("neededBy: expected 2026-12-29, got 2026-12-22");
            default -> throw new IllegalStateException("Read timed out");
        };

        Report report = run(3, generous()).run(STUBS, attempt);

        assertThat(report.cases()).extracting(c -> c.id() + " " + c.status() + " " + c.passes() + "/" + c.trials())
                .containsExactly("steady PASSED 3/3", "broken FAILED 0/3", "flaky FLAKY 2/3", "timeout ERROR 0/3");
        assertThat(report.summary()).containsExactly(
                "stub: 1 passed, 1 flaky, 1 failed, 1 errors, 0 not run, $0",
                "FAILED   broken       0/3  size: expected 9, got 19",
                "FLAKY    flaky        2/3  neededBy: expected 2026-12-29, got 2026-12-22",
                "ERROR    timeout      0/3  error: IllegalStateException: Read timed out");
    }

    @Test
    void whenTheBudgetRunsOutTheRestAreNotRunRatherThanFailed() {
        ScriptedChatModel model = new ScriptedChatModel();          // 900 tokens in and 60 out for every call
        ReaderEvalSet.CASES.forEach(c -> model.answers(ScriptedAnswers.perfect(c)));
        EvalBudget budget = new EvalBudget(new BigDecimal("0.01"), ModelPrice.OPUS_5_6);   // $0.0048 a call
        RequestReader reader = new RequestReader(ChatClient.builder(model).defaultAdvisors(budget).build(),
                ReaderEvalSet.CLOCK);

        Report report = run(1, budget).run(ReaderEvalSet.CASES, c -> ReaderGrader.grade(c, reader.read(c.text())));

        assertThat(budget.rounds()).isEqualTo(3);                   // the third call took it past $0.01
        assertThat(report.spentUsd()).isEqualByComparingTo("0.0144");
        assertThat(report.count(Status.PASSED)).isEqualTo(3);
        assertThat(report.count(Status.NOT_RUN)).isEqualTo(ReaderEvalSet.CASES.size() - 3);
        assertThat(report.complete()).isFalse();
    }
    // endregion run-test

    @Test
    void aPerfectReaderPassesTheWholeSet() {
        ScriptedChatModel model = new ScriptedChatModel();
        ReaderEvalSet.CASES.forEach(c -> model.answers(ScriptedAnswers.perfect(c)));
        RequestReader reader = new RequestReader(ChatClient.create(model), ReaderEvalSet.CLOCK);

        Report report = run(1, generous()).run(ReaderEvalSet.CASES, c -> ReaderGrader.grade(c, reader.read(c.text())));

        assertThat(report.summary()).hasSize(1);
        assertThat(report.passRate()).isEqualTo(1.0);
        assertThat(report.complete()).isTrue();
    }

    @Test
    void aReportSurvivesBeingStoredAsTheBaseline() {
        Report report = run(3, generous()).run(STUBS.subList(0, 2), c -> c.id().equals("steady") ? Grade.pass()
                : Grade.fail("size: expected 9, got 19"));

        assertThat(Report.fromJson(report.toJson())).isEqualTo(report);
    }

    @Test
    void aRunNeedsAtLeastOneTrial() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> run(0, generous()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
