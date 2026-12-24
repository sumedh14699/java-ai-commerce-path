package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CartPricerTest {

    // region plain
    @Test
    void constructorInjectionMeansATestNeedsNoSpringAtAll() {
        CartPricer.PriceList prices = Map.of("RUN-9", 3_999_00L, "SOX-1", 199_00L)::get;
        CartPricer.Discounts none = subtotal -> 0;

        CartPricer pricer = new CartPricer(prices, none);

        assertThat(pricer.totalPaise(Map.of("RUN-9", 1, "SOX-1", 2))).isEqualTo(4_397_00L);
    }
    // endregion plain

    @Test
    void aDiscountNeverMakesTheTotalNegative() {
        CartPricer pricer = new CartPricer(sku -> 100_00L, subtotal -> subtotal * 2);

        assertThat(pricer.totalPaise(Map.of("SOX-1", 1))).isZero();
    }

    @Test
    void anEmptyCartCostsNothing() {
        CartPricer pricer = new CartPricer(sku -> 100_00L, subtotal -> 0);

        assertThat(pricer.totalPaise(Map.of())).isZero();
    }
}
