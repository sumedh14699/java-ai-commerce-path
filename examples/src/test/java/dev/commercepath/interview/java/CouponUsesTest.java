package dev.commercepath.interview.java;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * What the review finds, each shown on the class as it was submitted. The race in tryUse is not here: a test can
 * show it only by forcing threads into the gap, as the java-concurrency lesson's tests do.
 */
class CouponUsesTest {

    // region findings
    @Test
    void theAuthorsOwnTestPasses() {
        CouponUses uses = new CouponUses(1);

        assertThat(uses.tryUse("C1", "DIWALI10")).isTrue();
        assertThat(uses.tryUse("C1", "DIWALI10")).isFalse();
    }

    @Test
    void twoCustomersCanShareOneKey() {
        CouponUses uses = new CouponUses(1);

        assertThat(uses.tryUse("C1", "2SAVE")).isTrue();   // key "C12SAVE"
        // A different customer and a different coupon, refused: the same key
        assertThat(uses.tryUse("C12", "SAVE")).isFalse();
    }

    @Test
    void integerDivisionMakesEveryDiscountUnder100PercentZero() {
        CouponUses uses = new CouponUses(1);

        assertThat(uses.discountPaise(349_900, 10)).isZero();   // 10 / 100 == 0
        assertThat(uses.discountPaise(349_900, 100)).isEqualTo(349_900);
    }

    @Test
    void callersCanRewriteTheCounts() {
        CouponUses uses = new CouponUses(1);
        uses.tryUse("C1", "DIWALI10");

        uses.usesSoFar().clear();   // any caller, from any thread

        assertThat(uses.tryUse("C1", "DIWALI10")).isTrue();     // a second use
    }
    // endregion findings
}
