package dev.commercepath.interview.java;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class CouponUsesFixedTest {

    // region fixed-checks
    @Test
    void eachCustomerAndCouponHasItsOwnCount() {
        CouponUsesFixed uses = new CouponUsesFixed(1);

        assertThat(uses.tryUse("C1", "2SAVE")).isTrue();
        assertThat(uses.tryUse("C12", "SAVE")).isTrue();
        assertThat(uses.tryUse("C1", "2SAVE")).isFalse();
    }

    @Test
    void discountsRoundOnceHalfUp() {
        CouponUsesFixed uses = new CouponUsesFixed(1);

        assertThat(uses.discountPaise(349_900, 10)).isEqualTo(34_990);
        assertThat(uses.discountPaise(4_999, 15)).isEqualTo(750);   // 749.85
        assertThat(uses.discountPaise(33_333, 10)).isEqualTo(3_333); // 3,333.3
        assertThatThrownBy(() -> uses.discountPaise(1_000, 110))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void callersGetACopy() {
        CouponUsesFixed uses = new CouponUsesFixed(1);
        uses.tryUse("C1", "DIWALI10");

        assertThatThrownBy(() -> uses.usesSoFar().clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(uses.tryUse("C1", "DIWALI10")).isFalse();
    }

    @RepeatedTest(20)
    void manyThreadsNeverPassTheLimit() throws Exception {
        CouponUsesFixed uses = new CouponUsesFixed(3);
        int threads = 32;
        CyclicBarrier start = new CyclicBarrier(threads);
        List<Future<Boolean>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return uses.tryUse("C1", "DIWALI10");
                }));
            }
            int allowed = 0;
            for (Future<Boolean> result : results) {
                allowed += result.get() ? 1 : 0;
            }
            assertThat(allowed).isEqualTo(3);
        }
    }
    // endregion fixed-checks
}
