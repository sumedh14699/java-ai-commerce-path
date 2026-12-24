package dev.commercepath.ai.evals;

import java.util.List;

/** The grade of one trial: passed, or the list of what was wrong, written so a person can act on it. */
public record Grade(boolean passed, List<String> problems) {

    public Grade {
        problems = List.copyOf(problems);
    }

    public static Grade pass() {
        return new Grade(true, List.of());
    }

    public static Grade fail(String problem) {
        return new Grade(false, List.of(problem));
    }

    public static Grade of(List<String> problems) {
        return new Grade(problems.isEmpty(), problems);
    }
}
