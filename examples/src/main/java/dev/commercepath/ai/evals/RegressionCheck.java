package dev.commercepath.ai.evals;

import dev.commercepath.ai.evals.EvalRun.CaseResult;
import dev.commercepath.ai.evals.EvalRun.Report;
import dev.commercepath.ai.evals.EvalRun.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Compares a new run with the baseline, case by case. It blocks a change when a case that passed now fails, when
 * a must-pass case slips, or when the run is incomplete. It never compares averages alone.
 */
public final class RegressionCheck {

    /** Blocking reasons stop the change. Notes are worth reading but do not stop it. */
    public record Verdict(boolean ok, List<String> blocking, List<String> notes) {
    }

    // region compare
    public static Verdict compare(Report baseline, Report candidate) {
        List<String> blocking = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        Set<String> before = ids(baseline);
        Set<String> after = ids(candidate);
        if (!before.equals(after)) {
            blocking.add("The case set changed (added " + minus(after, before) + ", removed " + minus(before, after)
                    + "). Run the baseline again on the new set before comparing.");
            return new Verdict(false, blocking, notes);
        }
        for (CaseResult now : candidate.cases()) {
            Status then = baseline.find(now.id()).orElseThrow().status();
            Status status = now.status();
            String counts = " (" + now.passes() + "/" + now.trials() + ")"
                    + (now.problems().isEmpty() ? "" : ": " + String.join("; ", now.problems()));
            if (status == Status.NOT_RUN || status == Status.ERROR) {
                blocking.add(now.id() + " could not be graded, " + status + counts);
            } else if (now.mustPass() && status != Status.PASSED) {
                blocking.add(now.id() + " must pass every trial" + counts);
            } else if (then == Status.PASSED && status == Status.FAILED) {
                blocking.add(now.id() + " passed before and fails now" + counts);
            } else if (then == Status.PASSED && status == Status.FLAKY) {
                notes.add(now.id() + " passed every trial before, not now" + counts);
            } else if (then != Status.PASSED && status == Status.PASSED) {
                notes.add(now.id() + " passes now; it was " + then);
            }
        }
        return new Verdict(blocking.isEmpty(), blocking, notes);
    }
    // endregion compare

    private static Set<String> ids(Report report) {
        return report.cases().stream().map(CaseResult::id).collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> minus(Set<String> a, Set<String> b) {
        Set<String> rest = new TreeSet<>(a);
        rest.removeAll(b);
        return rest;
    }

    private RegressionCheck() {
    }
}
