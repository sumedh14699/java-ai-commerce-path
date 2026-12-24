package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.basics.DailySpendLimit;
import dev.commercepath.ai.basics.ModelPrice;
import dev.commercepath.ai.evals.EvalRun.CaseResult;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.evals.EvalRun.Status;
import dev.commercepath.ai.evals.JudgeAgreement.Agreement;
import dev.commercepath.ai.springai.ScriptedChatModel;
import dev.commercepath.ai.springai.SpendGuardAdvisor;
import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;

class EvalsPitfallsTest {

    final FakeAnthropicServer api = FakeAnthropicServer.start();

    @AfterEach
    void stop() {
        api.close();
    }

    static CaseResult result(String id, int passes) {
        return new CaseResult(id, "plain", false, 3, passes, 0,
                passes == 3 ? List.of() : List.of("size: expected 9, got 19"), null);
    }

    // region average
    @Test
    void theSamePassRateCanHideACaseThatBroke() {
        Report baseline = new Report("prompt v1", List.of(result("plain-1", 3), result("format-2", 0)), BigDecimal.ZERO);
        Report candidate = new Report("prompt v2", List.of(result("plain-1", 0), result("format-2", 3)), BigDecimal.ZERO);

        assertThat(candidate.passRate()).isEqualTo(baseline.passRate());           // 50% both times
        RegressionCheck.Verdict verdict = RegressionCheck.compare(baseline, candidate);
        assertThat(verdict.ok()).isFalse();
        assertThat(verdict.blocking()).containsExactly(
                "plain-1 passed before and fails now (0/3): size: expected 9, got 19");
        assertThat(verdict.notes()).containsExactly("format-2 passes now; it was FAILED");
    }
    // endregion average

    // region one-trial
    @Test
    void oneTrialCannotTellASteadyCaseFromALuckyOne() {
        record Dates(String id, String tag, boolean mustPass) implements EvalCase {
        }
        List<Dates> cases = List.of(new Dates("dates-1", "dates", false));
        AtomicInteger calls = new AtomicInteger();
        java.util.function.Function<Dates, Grade> everyOtherTime = c -> calls.incrementAndGet() % 2 == 1
                ? Grade.pass() : Grade.fail("neededBy: expected 2026-12-29, got 2026-12-22");
        EvalBudget budget = new EvalBudget(BigDecimal.ONE, ModelPrice.OPUS_5_6);

        Status once = new EvalRun("once", 1, budget, ObservationRegistry.NOOP, Tracer.NOOP)
                .run(cases, everyOtherTime).cases().getFirst().status();
        Status fourTimes = new EvalRun("four", 4, budget, ObservationRegistry.NOOP, Tracer.NOOP)
                .run(cases, everyOtherTime).cases().getFirst().status();

        assertThat(once).isEqualTo(Status.PASSED);
        assertThat(fourTimes).isEqualTo(Status.FLAKY);
    }
    // endregion one-trial

    // region spring-judge
    @Test
    void springAisEvaluatorsPassOnlyOnABareYes() {
        EvaluationRequest request = new EvaluationRequest("Can I return unworn shoes?",
                List.of(new Document("Unworn shoes can be returned within 30 days of delivery.")),
                "Yes, within 30 days of delivery.");

        EvaluationResponse bare = new RelevancyEvaluator(ChatClient.builder(new ScriptedChatModel().answers("YES")))
                .evaluate(request);
        EvaluationResponse sentence = new RelevancyEvaluator(ChatClient.builder(new ScriptedChatModel()
                .answers("Yes.")))
                .evaluate(request);
        EvaluationResponse reasoned = FactCheckingEvaluator.builder(ChatClient.builder(new ScriptedChatModel()
                .answers("Yes, the document supports the claim.")))
                .build().evaluate(request);

        assertThat(bare.isPass()).isTrue();
        assertThat(sentence.isPass()).isFalse();        // the judge agreed; the parser did not
        assertThat(reasoned.isPass()).isFalse();
        assertThat(reasoned.getFeedback()).isEmpty();   // and nothing says why
    }
    // endregion spring-judge

    // region always-yes
    @Test
    void aJudgeNobodyCheckedCanPassEverything() {
        ScriptedChatModel model = new ScriptedChatModel();
        JudgeAgreementTest.LABELLED.forEach(l -> model.answers(JudgeAgreementTest.verdict(true)));

        Agreement agreement = JudgeAgreement.measure(new Judge(ChatClient.create(model)), JudgeAgreementTest.LABELLED);

        assertThat(agreement.rate()).isEqualTo(0.5);
        assertThat(agreement.falsePasses()).isEqualTo(2);   // every unsupported answer let through
    }
    // endregion always-yes

    // region guard-once
    @Test
    void aLimitCheckedOncePerCallIsPassedInsideOneToolLoop() {
        EvalBudgetTest.scriptThreeRounds(api);
        DailySpendLimit limit = new DailySpendLimit(new BigDecimal("0.005"), ReaderEvalSet.CLOCK);
        SpendGuardAdvisor guard = new SpendGuardAdvisor(limit, ModelPrice.OPUS_5_6);   // from the Spring AI lesson

        String answer = EvalBudgetTest.client(api, guard).prompt("Running shoes under ₹4,000, size 9")
                .tools(new ShopTools(Shop.withSampleCatalogue())).call().content();

        assertThat(answer).isEqualTo("The Trail Runner 2 is ₹3,499.");
        assertThat(api.requests()).hasSize(3);
        // It saw all three rounds, but checked the limit only before the first: $0.0144 against $0.005.
        assertThat(limit.spentToday()).isEqualByComparingTo("0.0144");
        assertThatThrownBy(limit::check).isInstanceOf(DailySpendLimit.LimitReached.class);
    }
    // endregion guard-once
}
