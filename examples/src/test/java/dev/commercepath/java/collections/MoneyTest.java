package dev.commercepath.java.collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void givesEveryAmountTwoDecimalPlaces() {
        assertThat(Money.normalise(new BigDecimal("499")).toPlainString()).isEqualTo("499.00");
        assertThat(Money.normalise(new BigDecimal("499.0")).toPlainString()).isEqualTo("499.00");
        assertThat(Money.normalise(new BigDecimal("499.000")).toPlainString()).isEqualTo("499.00");
    }

    @Test
    void makesEqualAmountsEqualKeys() {
        assertThat(Money.normalise(new BigDecimal("2.0"))).isEqualTo(Money.normalise(new BigDecimal("2.00")));
    }

    @Test
    void refusesToRoundSilently() {
        assertThatThrownBy(() -> Money.normalise(new BigDecimal("0.001"))).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void countsDistinctAmounts() {
        assertThat(Money.distinctAmounts(List.of())).isEmpty();
        assertThat(Money.distinctAmounts(List.of(new BigDecimal("1")))).hasSize(1);
        assertThat(Money.distinctAmounts(List.of(new BigDecimal("1"), new BigDecimal("1.0"), new BigDecimal("2"))))
                .hasSize(2);
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> Money.normalise(null)).isInstanceOf(NullPointerException.class);
    }
}
