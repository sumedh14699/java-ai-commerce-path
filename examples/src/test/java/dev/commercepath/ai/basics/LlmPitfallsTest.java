package dev.commercepath.ai.basics;

import static dev.commercepath.ai.basics.ModelPrice.OPUS_5_6;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LlmPitfallsTest {

    // region whole-catalogue
    @Test
    void sendingTheWholeCatalogueInEveryPromptCostsAboutSixtyFiveTimesMore() {
        long products = 5_000;
        long tokensPerProduct = 60;  // assumed: name, brand, sizes and price in one line
        long otherTokens = 1_000;    // instructions and the customer's request
        long answerTokens = 500;

        CallUsage everything = CallUsage.of(products * tokensPerProduct + otherTokens, answerTokens);
        CallUsage twentyFound = CallUsage.of(20 * tokensPerProduct + otherTokens, answerTokens);

        assertThat(CostMeter.cost(OPUS_5_6, everything)).isEqualByComparingTo("1.214");
        assertThat(CostMeter.cost(OPUS_5_6, twentyFound)).isEqualByComparingTo("0.0188");
        assertThat(CostMeter.perDay(OPUS_5_6, everything, 20_000)).isEqualByComparingTo("24280");
    }
    // endregion whole-catalogue
}
