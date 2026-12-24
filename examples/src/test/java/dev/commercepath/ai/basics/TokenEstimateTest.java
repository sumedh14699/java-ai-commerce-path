package dev.commercepath.ai.basics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenEstimateTest {

    @Test
    void estimatesTwoAndAHalfCharactersPerToken() {
        assertThat(TokenEstimate.of("x".repeat(2_500_000))).isEqualTo(1_000_000);
        assertThat(TokenEstimate.of("")).isZero();
    }

    @Test
    void roundsUpSoAPartTokenCountsAsAWholeOne() {
        assertThat(TokenEstimate.of("a")).isEqualTo(1);
        assertThat(TokenEstimate.of("abc")).isEqualTo(2);
    }
}
