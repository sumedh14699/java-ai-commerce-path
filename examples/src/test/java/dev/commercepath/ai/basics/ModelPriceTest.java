package dev.commercepath.ai.basics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ModelPriceTest {

    @Test
    void haikuSwitchesToItsLongPromptPricesAbove100000Tokens() {
        assertThat(ModelPrice.HAIKU_5_5.forPromptOf(100_000)).isSameAs(ModelPrice.HAIKU_5_5);

        ModelPrice longPrompt = ModelPrice.HAIKU_5_5.forPromptOf(100_001);
        assertThat(longPrompt.inputPerMillion()).isEqualByComparingTo("0.50");
        assertThat(longPrompt.outputPerMillion()).isEqualByComparingTo("2.50");
    }

    @Test
    void opusAndSonnetHaveOnePriceWhateverThePromptLength() {
        assertThat(ModelPrice.OPUS_5_6.forPromptOf(900_000)).isSameAs(ModelPrice.OPUS_5_6);
        assertThat(ModelPrice.SONNET_5_6.forPromptOf(900_000)).isSameAs(ModelPrice.SONNET_5_6);
    }
}
