package dev.commercepath.dsa.stack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** The same rules are evaluated by the visualizer test in tests/unit/algorithms/stack.test.ts. */
class PromotionRuleTest {

    private static final String RULE = "AND(MEMBER, OR(COUPON, FIRST_ORDER), NOT(SALE_ITEM))";

    @Test
    void evaluatesNestedRules() {
        assertThat(PromotionRule.evaluate(RULE, Set.of("MEMBER", "COUPON"))).isTrue();
        assertThat(PromotionRule.evaluate(RULE, Set.of("MEMBER"))).isFalse();                       // OR fails
        assertThat(PromotionRule.evaluate(RULE, Set.of("MEMBER", "FIRST_ORDER", "SALE_ITEM"))).isFalse(); // NOT fails
    }

    @Test
    void acceptsASingleFact() {
        assertThat(PromotionRule.evaluate("MEMBER", Set.of("MEMBER"))).isTrue();
        assertThat(PromotionRule.evaluate("  MEMBER  ", Set.of())).isFalse();
    }

    @Test
    void handlesDeepNestingWithoutRecursion() {
        String rule = "NOT(".repeat(10_000) + "MEMBER" + ")".repeat(10_000);
        assertThat(PromotionRule.evaluate(rule, Set.of("MEMBER"))).isTrue();   // an even number of NOTs cancels out
        assertThat(PromotionRule.evaluate("NOT(" + rule + ")", Set.of("MEMBER"))).isFalse();
    }

    @Test
    void rejectsMalformedRules() {
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(MEMBER", Set.of())).hasMessageContaining("not closed");
        assertThatThrownBy(() -> PromotionRule.evaluate("MEMBER)", Set.of())).hasMessageContaining("nothing open");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND()", Set.of())).hasMessageContaining("at least one");
        assertThatThrownBy(() -> PromotionRule.evaluate("NOT(A, B)", Set.of())).hasMessageContaining("exactly one");
        assertThatThrownBy(() -> PromotionRule.evaluate("A B", Set.of())).hasMessageContaining("after the end");
        assertThatThrownBy(() -> PromotionRule.evaluate("", Set.of())).hasMessageContaining("Empty");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(member)", Set.of())).hasMessageContaining("Unexpected");
        assertThatThrownBy(() -> PromotionRule.evaluate("A, B", Set.of())).hasMessageContaining("comma");
    }

    @Test
    void rejectsMissingAndMisplacedCommas() {
        assertThatThrownBy(() -> PromotionRule.evaluate("OR(COUPON FIRST_ORDER)", Set.of())).hasMessageContaining("Expected a comma before FIRST_ORDER");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(A NOT(B))", Set.of())).hasMessageContaining("Expected a comma before NOT(");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(A,,B)", Set.of())).hasMessageContaining("must follow a rule");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(,A)", Set.of())).hasMessageContaining("must follow a rule");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(A,)", Set.of())).hasMessageContaining("right after a comma");
        assertThatThrownBy(() -> PromotionRule.evaluate("AND(A)NOT(B)", Set.of())).hasMessageContaining("after the end");
    }
}
