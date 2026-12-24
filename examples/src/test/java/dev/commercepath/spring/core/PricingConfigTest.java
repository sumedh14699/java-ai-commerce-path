package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class PricingConfigTest {

    // region context
    @Test
    void theContainerBuildsTheCartPricerFromTheOtherBeans() {
        try (var context = new AnnotationConfigApplicationContext(PricingConfig.class)) {
            CartPricer pricer = context.getBean(CartPricer.class);

            assertThat(pricer.totalPaise(Map.of("RUN-9", 1, "SOX-1", 2))).isEqualTo(4_397_00L);
            assertThat(pricer.totalPaise(Map.of("RUN-9", 2))).isEqualTo(7_198_20L);   // 10% off ₹7,998
            assertThat(context.getBean(CartPricer.class)).isSameAs(pricer);          // a singleton
        }
    }
    // endregion context

    @Test
    void anUnknownSkuFailsLoudly() {
        try (var context = new AnnotationConfigApplicationContext(PricingConfig.class)) {
            CartPricer pricer = context.getBean(CartPricer.class);

            assertThatThrownBy(() -> pricer.totalPaise(Map.of("NOPE-1", 1)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("unknown SKU NOPE-1");
        }
    }
}
