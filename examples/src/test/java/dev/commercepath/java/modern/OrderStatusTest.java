package dev.commercepath.java.modern;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class OrderStatusTest {

    @Test
    void allowsCancellingOnlyBeforeShipping() {
        assertThat(Arrays.stream(OrderStatus.values()).filter(OrderStatus::canCancel))
                .containsExactly(OrderStatus.PLACED, OrderStatus.PAID, OrderStatus.PACKED);
    }

    @Test
    void hasAMessageForEveryStatus() {
        for (OrderStatus status : OrderStatus.values()) {
            assertThat(status.customerMessage(null)).isNotBlank();
        }
        assertThat(OrderStatus.SHIPPED.customerMessage(LocalDate.of(2026, 12, 28)))
                .isEqualTo("On its way, arriving on 2026-12-28.");
        assertThat(OrderStatus.SHIPPED.customerMessage(null)).isEqualTo("On its way, arriving soon.");
        assertThat(OrderStatus.PAID.customerMessage(null)).isEqualTo(OrderStatus.PLACED.customerMessage(null));
    }
}
