package dev.commercepath.ai.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.evals.EvalRun.CaseResult;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.evals.RegressionCheck.Verdict;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegressionCheckTest {

    static CaseResult result(String id, boolean mustPass, int passes, int trials) {
        return new CaseResult(id, "plain", mustPass, trials, passes, 0,
                passes == trials ? List.of() : List.of("size: expected 9, got 19"), null);
    }

    static Report report(CaseResult... cases) {
        return new Report("reader", List.of(cases), BigDecimal.ZERO);
    }

    // region gate-test
    @Test
    void aMustPassCaseThatSlipsOnceBlocksTheChange() {
        Report baseline = report(result("injection-1", true, 3, 3), result("plain-2", false, 3, 3));
        Report candidate = report(result("injection-1", true, 2, 3), result("plain-2", false, 3, 3));

        assertThat(RegressionCheck.compare(baseline, candidate).blocking())
                .containsExactly("injection-1 must pass every trial (2/3): size: expected 9, got 19");
    }

    @Test
    void aRunThatDidNotFinishCannotApproveAChange() {
        Report baseline = report(result("plain-1", false, 3, 3), result("plain-2", false, 3, 3));
        Report candidate = report(result("plain-1", false, 3, 3), result("plain-2", false, 0, 0));

        Verdict verdict = RegressionCheck.compare(baseline, candidate);

        assertThat(verdict.ok()).isFalse();
        assertThat(verdict.blocking()).containsExactly("plain-2 could not be graded, NOT_RUN (0/0)");
    }

    @Test
    void aCaseThatBecameFlakyIsNotedButDoesNotBlock() {
        Report baseline = report(result("dates-1", false, 3, 3));
        Report candidate = report(result("dates-1", false, 2, 3));

        Verdict verdict = RegressionCheck.compare(baseline, candidate);

        assertThat(verdict.ok()).isTrue();
        assertThat(verdict.notes()).containsExactly(
                "dates-1 passed every trial before, not now (2/3): size: expected 9, got 19");
    }
    // endregion gate-test

    @Test
    void runsOfDifferentCaseSetsAreNotCompared() {
        Report baseline = report(result("plain-1", false, 3, 3));
        Report candidate = report(result("plain-1", false, 3, 3), result("plain-3", false, 3, 3));

        assertThat(RegressionCheck.compare(baseline, candidate).blocking()).containsExactly(
                "The case set changed (added [plain-3], removed []). Run the baseline again on the new set before "
                        + "comparing.");
    }

    @Test
    void theSameResultsPass() {
        Report baseline = report(result("plain-1", false, 3, 3), result("plain-2", false, 0, 3));

        assertThat(RegressionCheck.compare(baseline, baseline)).isEqualTo(new Verdict(true, List.of(), List.of()));
    }
}
