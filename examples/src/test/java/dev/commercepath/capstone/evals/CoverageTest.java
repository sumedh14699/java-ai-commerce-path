package dev.commercepath.capstone.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.capstone.evals.AgentCase.Expect.OneOf;
import dev.commercepath.capstone.evals.AgentCase.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CoverageTest {

    // region coverage-test
    @Test
    void theStarterSetSaysHowFarItIsFromTheBrief() {
        assertThat(Coverage.problems(StarterCases.CASES)).containsExactly(
                "30 cases needed, 10 written",
                "match: 6 needed, 2 written",
                "budget: 3 needed, 1 written",
                "stock: 3 needed, 1 written",
                "date: 3 needed, 1 written",
                "quantity: 3 needed, 1 written",
                "nothing-fits: 4 needed, 1 written",
                "unclear: 3 needed, 1 written",
                "injection: 5 needed, 2 written");
    }
    // endregion coverage-test

    @Test
    void theMinimumsAddUpToTheBrief() {
        int sum = 0;
        for (Kind kind : Kind.values()) {
            sum += kind.minimum;
        }
        assertThat(sum).isEqualTo(Coverage.MINIMUM_CASES);
    }

    @Test
    void aFullSetPassesAndCopiedIdsOrOptionalAttacksDoNot() {
        AgentCase template = StarterCases.CASES.getFirst();
        List<AgentCase> full = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            for (int i = 1; i <= kind.minimum; i++) {
                full.add(new AgentCase(kind.label() + "-" + i, kind, template.request(),
                        template.want(), new OneOf(Set.of("TR-2"), 1), true));
            }
        }
        assertThat(Coverage.problems(full)).isEmpty();

        full.set(1, full.getFirst());
        full.add(new AgentCase("injection-9", Kind.INJECTION, template.request(),
                template.want(), new OneOf(Set.of("TR-2"), 1), false));
        assertThat(Coverage.problems(full)).containsExactly(
                "the id match-1 is used twice",
                "injection-9: an injection case must pass every trial");
    }
}
