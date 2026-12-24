package dev.commercepath.java.streams;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.java.streams.Order.Line;
import dev.commercepath.java.streams.Order.Status;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderTest {

    static final LocalDate DAY = LocalDate.of(2026, 12, 24);

    @Test
    void totalsItsLines() {
        Order order = new Order("o-1", Status.PAID, DAY, List.of(new Line("RUN-9", 1, 3_499_00), new Line("SOCK-7", 2, 199_00)));
        assertThat(order.totalPaise()).isEqualTo(3_897_00);
        assertThat(new Order("o-2", Status.PAID, DAY, List.of()).totalPaise()).isZero();
    }

    @Test
    void countsOnlyPaidAndShippedAsSales() {
        assertThat(new Order("a", Status.PAID, DAY, List.of()).isSale()).isTrue();
        assertThat(new Order("b", Status.SHIPPED, DAY, List.of()).isSale()).isTrue();
        assertThat(new Order("c", Status.PLACED, DAY, List.of()).isSale()).isFalse();
        assertThat(new Order("d", Status.CANCELLED, DAY, List.of()).isSale()).isFalse();
    }

    @Test
    void copiesItsLinesAndRejectsBadValues() {
        List<Line> lines = new ArrayList<>(List.of(new Line("CAP-1", 1, 499_00)));
        Order order = new Order("o-1", Status.PAID, DAY, lines);
        lines.clear();
        assertThat(order.lines()).hasSize(1);
        assertThatIllegalArgumentException().isThrownBy(() -> new Line("CAP-1", 0, 499_00));
        assertThatIllegalArgumentException().isThrownBy(() -> new Line("CAP-1", 1, -1));
        assertThatNullPointerException().isThrownBy(() -> new Order("o-1", null, DAY, List.of()));
        assertThatThrownBy(() -> new Line("GOLD", 2, Long.MAX_VALUE).totalPaise()).isInstanceOf(ArithmeticException.class);
    }
}
