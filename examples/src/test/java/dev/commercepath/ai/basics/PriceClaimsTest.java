package dev.commercepath.ai.basics;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PriceClaimsTest {

    // region claims-test
    private final Set<BigDecimal> servicePrices = Set.of(new BigDecimal("3999"), new BigDecimal("4299.00"));

    @Test
    void findsAPriceTheModelMadeUp() {
        String answer = "The Stride 2 is ₹3,499 and the Pace Runner is Rs. 3999 in size 9.";

        assertThat(PriceClaims.unsupported(answer, servicePrices)).containsExactly("₹3,499");
    }

    @Test
    void acceptsPricesTheServiceReturnedInAnyCommonFormat() {
        String answer = "Pace Runner: ₹3,999. Trail Pro: INR 4,299.00, or Rs 4299.";

        assertThat(PriceClaims.unsupported(answer, servicePrices)).isEmpty();
    }

    @Test
    void readsIndianDigitGrouping() {
        assertThat(PriceClaims.unsupported("The watch is ₹1,29,999.", Set.of(new BigDecimal("129999"))))
                .isEmpty();
    }
    // endregion claims-test
}
