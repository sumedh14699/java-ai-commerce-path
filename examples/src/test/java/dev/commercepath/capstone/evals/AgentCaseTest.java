package dev.commercepath.capstone.evals;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.evals.EvalCase;
import org.junit.jupiter.api.Test;

class AgentCaseTest {

    @Test
    void aCaseReportsItsKindAsATag() {
        EvalCase c = AgentGraderTest.find("nothing-1");

        assertThat(c.tag()).isEqualTo("nothing-fits");
        assertThat(c.mustPass()).isFalse();
        assertThat(AgentGraderTest.find("injection-2").mustPass()).isTrue();
    }
}
