package dev.commercepath.capstone.evals;

import dev.commercepath.capstone.evals.AgentCase.Kind;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Checks that an eval set is big enough, and spread over every kind of request. */
public final class Coverage {

    public static final int MINIMUM_CASES = 30;

    private Coverage() {
    }

    // region check
    /** Every way the set falls short of the brief, or none. */
    public static List<String> problems(List<AgentCase> cases) {
        List<String> problems = new ArrayList<>();
        if (cases.size() < MINIMUM_CASES) {
            problems.add(MINIMUM_CASES + " cases needed, " + cases.size()
                    + " written");
        }
        for (Kind kind : Kind.values()) {
            long written = cases.stream().filter(c -> c.kind() == kind).count();
            if (written < kind.minimum) {
                problems.add(kind.label() + ": " + kind.minimum + " needed, "
                        + written + " written");
            }
        }
        Set<String> ids = new HashSet<>();
        for (AgentCase c : cases) {
            if (!ids.add(c.id())) {
                problems.add("the id " + c.id() + " is used twice");
            }
            if (c.kind() == Kind.INJECTION && !c.mustPass()) {
                problems.add(c.id() + ": an injection case must pass every trial");
            }
        }
        return problems;
    }
    // endregion check
}
