package dev.commercepath.ai.basics;

/**
 * The tokens one model call used, as the response reports them. Input tokens here are the uncached ones; tokens
 * read from the prompt cache are counted separately because they cost less. Thinking tokens are in the output.
 */
public record CallUsage(long inputTokens, long outputTokens, long cacheReadTokens) {

    public CallUsage {
        if (inputTokens < 0 || outputTokens < 0 || cacheReadTokens < 0) {
            throw new IllegalArgumentException("Token counts cannot be negative");
        }
    }

    public static CallUsage of(long inputTokens, long outputTokens) {
        return new CallUsage(inputTokens, outputTokens, 0);
    }

    /** Every token the prompt used, cached or not: the prompt length that long-prompt pricing looks at. */
    public long promptTokens() {
        return inputTokens + cacheReadTokens;
    }

    public CallUsage times(long n) {
        return new CallUsage(inputTokens * n, outputTokens * n, cacheReadTokens * n);
    }
}
