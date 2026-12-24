package dev.commercepath.java.modern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CartTest {

    @Test
    void addsUpTheLines() {
        Cart cart = new Cart("c-1", List.of(
                new Cart.Line("RUN-9", 1, 3_499_00),
                new Cart.Line("SOCK-7", 3, 199_00)));
        assertThat(cart.totalPaise()).isEqualTo(4_096_00);
        assertThat(cart.lines().get(1).totalPaise()).isEqualTo(597_00);
    }

    @Test
    void handlesEmptyAndSingleCarts() {
        assertThat(new Cart("empty", List.of()).totalPaise()).isZero();
        assertThat(new Cart("one", List.of(new Cart.Line("CAP-1", 1, 499_00))).totalPaise()).isEqualTo(499_00);
    }

    @Test
    void keepsRepeatedSkusAsSeparateLines() {
        Cart cart = new Cart("c-1", List.of(new Cart.Line("RUN-9", 1, 3_499_00), new Cart.Line("RUN-9", 1, 3_499_00)));
        assertThat(cart.lines()).hasSize(2);   // merging lines is the exercise in java-collections
        assertThat(cart.totalPaise()).isEqualTo(6_998_00);
    }

    @Test
    void cannotBeChangedFromOutside() {
        List<Cart.Line> lines = new ArrayList<>(List.of(new Cart.Line("RUN-9", 1, 3_499_00)));
        Cart cart = new Cart("c-1", lines);
        lines.clear();
        assertThat(cart.lines()).hasSize(1);
        assertThatThrownBy(() -> cart.lines().add(new Cart.Line("CAP-1", 1, 1)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rejectsBadLines() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Cart.Line("RUN-9", 0, 100)).withMessageContaining("RUN-9");
        assertThatIllegalArgumentException().isThrownBy(() -> new Cart.Line("RUN-9", 1, -1));
        assertThatNullPointerException().isThrownBy(() -> new Cart.Line(null, 1, 100));
        assertThatNullPointerException().isThrownBy(() -> new Cart("c-1", Arrays.asList((Cart.Line) null)));
        assertThatNullPointerException().isThrownBy(() -> new Cart(null, List.of()));
    }

    @Test
    void failsLoudlyInsteadOfOverflowing() {
        assertThatThrownBy(() -> new Cart.Line("GOLD-1", 3, Long.MAX_VALUE / 2).totalPaise())
                .isInstanceOf(ArithmeticException.class);
        Cart huge = new Cart("c-1", List.of(new Cart.Line("A", 1, Long.MAX_VALUE), new Cart.Line("B", 1, 1)));
        assertThatThrownBy(huge::totalPaise).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void totalsALargeCart() {
        List<Cart.Line> lines = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            lines.add(new Cart.Line("SKU-" + i, 1 + i % 3, 100));
        }
        long expected = 0;
        for (int i = 0; i < 100_000; i++) {
            expected += 100L * (1 + i % 3);
        }
        assertThat(new Cart("big", lines).totalPaise()).isEqualTo(expected);
    }
}
