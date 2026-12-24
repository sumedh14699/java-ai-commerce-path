package dev.commercepath.commerce.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({
        "349900, 10, 34990",
        "99999, 10, 10000",     // 9999.9 paise rounds up
        "5, 10, 1",             // half a paisa rounds away from zero
        "-5, 10, -1",           // and so does minus half a paisa
        "4, 10, 0",
        "0, 10, 0",
        "349900, 0, 0",
        "349900, 100, 349900"})
    void percentOfRoundsToTheNearestPaisa(long paise, int percent, long expected) {
        assertThat(Money.percentOf(paise, percent)).isEqualTo(expected);
    }

    @Test
    void aSplitAddsUpToTheAmount() {
        long[] parts = Money.split(100_00, List.of(1L, 1L, 1L));

        assertThat(parts).containsExactly(3334, 3333, 3333);
        assertThat(Arrays.stream(parts).sum()).isEqualTo(100_00);
    }

    // region split-test
    @Test
    void aSplitFollowsTheWeights() {
        // ₹500 across lines of ₹3,499, ₹799 and ₹2,499
        long[] parts = Money.split(500_00, List.of(3_499_00L, 799_00L, 2_499_00L));

        assertThat(parts).containsExactly(25739, 5878, 18383);
        assertThat(Arrays.stream(parts).sum()).isEqualTo(500_00);
    }
    // endregion split-test

    @Test
    void theLeftoverPaiseGoToTheLargestLosses() {
        // exact shares 1.4, 2.6 and 1.0: the line that lost 0.6 gets the one paisa left
        assertThat(Money.split(5, List.of(7L, 13L, 5L))).containsExactly(1, 3, 1);
    }

    @Test
    void edgeCasesOfASplit() {
        assertThat(Money.split(0, List.of())).isEmpty();
        assertThat(Money.split(0, List.of(0L, 0L))).containsExactly(0, 0);
        assertThat(Money.split(7, List.of(5L))).containsExactly(7);
        assertThat(Money.split(7, List.of(0L, 5L))).containsExactly(0, 7);
        assertThatThrownBy(() -> Money.split(7, List.of(0L, 0L))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.split(-7, List.of(1L))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.split(Long.MAX_VALUE, List.of(2L, 3L)))
                .isInstanceOf(ArithmeticException.class);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0 | ₹0.00", "5 | ₹0.05", "99900 | ₹999.00", "349900 | ₹3,499.00", "12345650 | ₹1,23,456.50",
        "1234567800 | ₹1,23,45,678.00", "-50000 | -₹500.00", "10000000 | ₹1,00,000.00"})
    void rupeesUseIndianGrouping(long paise, String text) {
        assertThat(Money.rupees(paise)).isEqualTo(text);
    }
}
