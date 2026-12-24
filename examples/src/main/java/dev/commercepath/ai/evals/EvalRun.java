package dev.commercepath.ai.evals;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs every case of an eval set several times, grades each trial, and reports per case. Cases run one after
 * another, so the budget is checked between them and each model call belongs to one case.
 */
public final class EvalRun {

    // region results
    public enum Status { PASSED, FLAKY, FAILED, ERROR, NOT_RUN }

    /** One case over all its trials. The problems and trace are from the first trial that did not pass. */
    public record CaseResult(String id, String tag, boolean mustPass, int trials, int passes, int errors,
            List<String> problems, String traceId) {

        public Status status() {
            if (trials == 0) {
                return Status.NOT_RUN;
            }
            if (errors > 0) {
                return Status.ERROR;             // the run could not grade it: a timeout, a broken judge
            }
            if (passes == trials) {
                return Status.PASSED;
            }
            return passes == 0 ? Status.FAILED : Status.FLAKY;
        }
    }
    // endregion results

    // region report
    /** A whole run. The label says what ran: the prompt version, the model, its settings. */
    public record Report(String label, List<CaseResult> cases, BigDecimal spentUsd) {

        public long count(Status status) {
            return cases.stream().filter(c -> c.status() == status).count();
        }

        /** Cases that passed every trial, out of all cases. A case that did not run is not a pass. */
        public double passRate() {
            return cases.isEmpty() ? 0 : (double) count(Status.PASSED) / cases.size();
        }

        public boolean complete() {
            return count(Status.NOT_RUN) == 0 && count(Status.ERROR) == 0;
        }

        public Optional<CaseResult> find(String id) {
            return cases.stream().filter(c -> c.id().equals(id)).findFirst();
        }

        public List<String> summary() {
            List<String> lines = new ArrayList<>();
            lines.add("%s: %d passed, %d flaky, %d failed, %d errors, %d not run, $%s".formatted(label,
                    count(Status.PASSED), count(Status.FLAKY), count(Status.FAILED), count(Status.ERROR),
                    count(Status.NOT_RUN), spentUsd.stripTrailingZeros().toPlainString()));
            for (CaseResult c : cases) {
                if (c.status() != Status.PASSED) {
                    lines.add("%-8s %-12s %d/%d  %s%s".formatted(c.status(), c.id(), c.passes(), c.trials(),
                            String.join("; ", c.problems()), c.traceId() == null ? "" : "  trace " + c.traceId()));
                }
            }
            return lines;
        }

        private static final JsonMapper JSON = JsonMapper.builder().build();

        /** Stored next to the eval set as the baseline the next run is compared with. */
        public String toJson() {
            return JSON.writeValueAsString(this);
        }

        public static Report fromJson(String json) {
            return JSON.readValue(json, Report.class);
        }
    }
    // endregion report

    private final String label;
    private final int trials;
    private final EvalBudget budget;
    private final ObservationRegistry observations;
    private final Tracer tracer;

    public EvalRun(String label, int trials, EvalBudget budget, ObservationRegistry observations, Tracer tracer) {
        if (trials < 1) {
            throw new IllegalArgumentException("Run each case at least once");
        }
        this.label = label;
        this.trials = trials;
        this.budget = budget;
        this.observations = observations;
        this.tracer = tracer;
    }

    // region run
    public <C extends EvalCase> Report run(List<C> cases, Function<C, Grade> attempt) {
        List<CaseResult> results = new ArrayList<>();
        boolean stopped = false;
        for (C c : cases) {
            if (!stopped && budget.exhausted()) {
                stopped = true;
            }
            if (stopped) {
                results.add(notRun(c));          // reported as not run: neither a pass nor a fail
                continue;
            }
            try {
                results.add(runCase(c, attempt));
            } catch (EvalBudget.BudgetReached reached) {
                stopped = true;                  // a case cut off part way is not graded at all
                results.add(notRun(c));
            }
        }
        return new Report(label, List.copyOf(results), budget.spentUsd());
    }

    private <C extends EvalCase> CaseResult runCase(C c, Function<C, Grade> attempt) {
        int passes = 0;
        int errors = 0;
        List<String> problems = List.of();
        String traceId = null;
        for (int trial = 1; trial <= trials; trial++) {
            Trial t = Observation.createNotStarted("eval.case", observations)
                    .lowCardinalityKeyValue("eval.set", label)
                    .highCardinalityKeyValue("eval.case.id", c.id())
                    .highCardinalityKeyValue("eval.trial", String.valueOf(trial))
                    .observe(() -> attempt(c, attempt));       // the model call's spans nest inside this one
            if (t.grade() != null && t.grade().passed()) {
                passes++;
                continue;
            }
            if (t.grade() == null) {
                errors++;
            }
            if (problems.isEmpty()) {
                problems = t.grade() == null ? List.of("error: " + t.error()) : t.grade().problems();
                traceId = t.traceId();
            }
        }
        return new CaseResult(c.id(), c.tag(), c.mustPass(), trials, passes, errors, problems, traceId);
    }

    private record Trial(Grade grade, String error, String traceId) {
    }

    private <C extends EvalCase> Trial attempt(C c, Function<C, Grade> attempt) {
        Span span = tracer.currentSpan();
        String traceId = span == null || span.context().traceId().isEmpty() ? null : span.context().traceId();
        try {
            return new Trial(attempt.apply(c), null, traceId);
        } catch (EvalBudget.BudgetReached reached) {
            throw reached;
        } catch (RuntimeException e) {
            return new Trial(null, e.getClass().getSimpleName() + ": " + e.getMessage(), traceId);
        }
    }
    // endregion run

    private static CaseResult notRun(EvalCase c) {
        return new CaseResult(c.id(), c.tag(), c.mustPass(), 0, 0, 0, List.of(), null);
    }
}
