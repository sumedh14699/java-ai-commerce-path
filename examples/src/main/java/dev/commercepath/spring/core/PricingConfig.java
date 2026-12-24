package dev.commercepath.spring.core;

import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// region config
/**
 * Tells Spring which objects to create and how to connect them. Each @Bean method's parameters are
 * filled with other beans of those types. proxyBeanMethods = false, because no @Bean method here
 * calls another one.
 */
@Configuration(proxyBeanMethods = false)
public class PricingConfig {

    @Bean
    CartPricer.PriceList priceList() {
        Map<String, Long> prices = Map.of("RUN-9", 3_999_00L, "SOX-1", 199_00L);
        return sku -> {
            Long price = prices.get(sku);
            if (price == null) {
                throw new IllegalArgumentException("unknown SKU " + sku);
            }
            return price;
        };
    }

    @Bean
    CartPricer.Discounts tenPercentOverFiveThousand() {
        return subtotal -> subtotal >= 5_000_00 ? subtotal / 10 : 0;
    }

    @Bean
    CartPricer cartPricer(CartPricer.PriceList prices, CartPricer.Discounts discounts) {
        return new CartPricer(prices, discounts);
    }
}
// endregion config
