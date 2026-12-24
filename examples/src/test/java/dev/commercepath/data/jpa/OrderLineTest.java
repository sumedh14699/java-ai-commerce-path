package dev.commercepath.data.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrderLineTest {

    @Test
    void aLineCostsItsPriceTimesItsQuantity() {
        OrderLine line = new OrderLine(new ShopOrder(1, "c-42"), new Product(3, "SOX-1", 199_00), 3);

        assertThat(line.totalPaise()).isEqualTo(597_00);
        assertThat(line.getQuantity()).isEqualTo(3);
    }
}
