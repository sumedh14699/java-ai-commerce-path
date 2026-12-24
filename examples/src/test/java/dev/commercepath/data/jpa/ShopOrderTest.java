package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** An entity is still a plain object: its own rules are tested without a database. */
class ShopOrderTest {

    @Test
    void theTotalAddsEveryLine() {
        ShopOrder order = new ShopOrder(1, "c-42");
        order.add(new Product(1, "RUN-9", 3_999_00), 1);
        order.add(new Product(3, "SOX-1", 199_00), 3);

        assertThat(order.totalPaise()).isEqualTo(4_596_00);
        assertThat(order.getLines()).hasSize(2);
    }

    @Test
    void linesCannotBeChangedFromOutside() {
        ShopOrder order = new ShopOrder(1, "c-42");

        assertThatThrownBy(() -> order.getLines().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> order.add(new Product(1, "RUN-9", 3_999_00), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
