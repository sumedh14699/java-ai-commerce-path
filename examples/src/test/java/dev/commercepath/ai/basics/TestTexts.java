package dev.commercepath.ai.basics;

/** Text of a known estimated size, so budget tests read in tokens. */
final class TestTexts {

    static String ofTokens(int tokens) {
        return "x".repeat((int) Math.floor(tokens * TokenEstimate.CHARS_PER_TOKEN));
    }

    private TestTexts() {
    }
}
