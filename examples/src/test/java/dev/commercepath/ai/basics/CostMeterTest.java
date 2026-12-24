package dev.commercepath.ai.basics;

import static dev.commercepath.ai.basics.ModelPrice.HAIKU_5_5;
import static dev.commercepath.ai.basics.ModelPrice.OPUS_5_6;
import static dev.commercepath.ai.basics.ModelPrice.SONNET_5_6;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CostMeterTest {

    // region cost-test
    @Test
    void matchesTheWorkedExampleOnThePricingPage() {
        // 50,000 input tokens at $4 per million, 15,000 output tokens at $20 per million
        assertThat(CostMeter.cost(OPUS_5_6, CallUsage.of(50_000, 15_000))).isEqualByComparingTo("0.50");

        // The same call with 40,000 of the input tokens read from the prompt cache at 0.05 times the price
        assertThat(CostMeter.cost(OPUS_5_6, new CallUsage(10_000, 15_000, 40_000)))
                .isEqualByComparingTo("0.348");
    }

    @Test
    void anOutputTokenCostsFiveInputTokens() {
        assertThat(CostMeter.cost(OPUS_5_6, CallUsage.of(0, 1_000)))
                .isEqualByComparingTo(CostMeter.cost(OPUS_5_6, CallUsage.of(5_000, 0)));
    }

    @Test
    void theSameDailyTrafficCostsFortyTimesMoreOnOneModelThanAnother() {
        CallUsage typical = CallUsage.of(3_000, 500); // assumed: a short prompt and answer, thinking included
        long requestsPerDay = 20_000;                 // assumed traffic

        assertThat(CostMeter.perDay(OPUS_5_6, typical, requestsPerDay)).isEqualByComparingTo("440.00");
        assertThat(CostMeter.perDay(SONNET_5_6, typical, requestsPerDay)).isEqualByComparingTo("220.00");
        assertThat(CostMeter.perDay(HAIKU_5_5, typical, requestsPerDay)).isEqualByComparingTo("11.00");
    }

    @Test
    void oneMoreTokenOfPromptCanMakeAHaikuRequestFiveTimesDearer() {
        assertThat(CostMeter.cost(HAIKU_5_5, CallUsage.of(100_000, 500))).isEqualByComparingTo("0.01025");
        assertThat(CostMeter.cost(HAIKU_5_5, CallUsage.of(100_001, 500))).isEqualByComparingTo("0.051251");
    }
    // endregion cost-test
}
