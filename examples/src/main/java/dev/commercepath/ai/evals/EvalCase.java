package dev.commercepath.ai.evals;

/** What the eval runner needs to know about any case, whatever it tests. */
public interface EvalCase {

    /** Stable for the life of the case, so results can be compared from one run to the next. */
    String id();

    /** The kind of input, such as "dates" or "injection", so a report can show where failures cluster. */
    String tag();

    /** A case that must pass every trial, whatever the overall pass rate. */
    boolean mustPass();
}
