package dev.commercepath.ai.evals;

import java.util.List;

/**
 * How often the judge agrees with people, on answers that people have already graded. Measure this before trusting
 * the judge, and again whenever its model or rubric changes.
 */
public final class JudgeAgreement {

    // region agreement
    /** An answer a person has graded. */
    public record Labelled(String extracts, String question, String answer, boolean supported) {
    }

    /**
     * A false pass is an unsupported answer the judge let through: the costly mistake for a help bot. A false
     * fail sends a good answer back for review.
     */
    public record Agreement(int cases, int agreed, int falsePasses, int falseFails, int errors) {

        public double rate() {
            return cases == 0 ? 0 : (double) agreed / cases;
        }
    }

    public static Agreement measure(Judge judge, List<Labelled> labelled) {
        int agreed = 0;
        int falsePasses = 0;
        int falseFails = 0;
        int errors = 0;
        for (Labelled l : labelled) {
            boolean judged;
            try {
                judged = judge.judge(l.extracts(), l.question(), l.answer()).supported();
            } catch (RuntimeException e) {
                errors++;                        // not counted as agreeing or disagreeing
                continue;
            }
            if (judged == l.supported()) {
                agreed++;
            } else if (judged) {
                falsePasses++;
            } else {
                falseFails++;
            }
        }
        return new Agreement(labelled.size(), agreed, falsePasses, falseFails, errors);
    }
    // endregion agreement

    private JudgeAgreement() {
    }
}
