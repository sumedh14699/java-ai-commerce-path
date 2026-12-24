package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PriceRoundingTest {

    @ParameterizedTest(name = "{1} paise to a step of {0} is {2}")
    @CsvSource({
            "100, 399949, 399900",   // ₹3,999.49 rounds down
            "100, 399950, 400000",   // ₹3,999.50 rounds up: halves go up
            "100, 400000, 400000",   // already whole
            "100, 0,      0",
            "1,   12345,  12345",    // a step of one paisa changes nothing
            "500, 249,    0",
            "500, 250,    500",
    })
    void roundsHalvesUp(long step, long price, long expected) {
        assertEquals(expected, new PriceRounding(step).round(price));
    }

    @Test
    void rejectsAStepBelowOneAndNegativePrices() {
        assertThatThrownBy(() -> new PriceRounding(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PriceRounding(100).round(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
