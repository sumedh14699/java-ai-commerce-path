package dev.commercepath.ai.basics;

import java.math.BigDecimal;

/**
 * A model's prices in US dollars per million tokens. The values below were copied from Anthropic's pricing page on
 * the date the lesson shows; prices change, so a real service reads them from configuration.
 */
public record ModelPrice(
        String model,
        BigDecimal inputPerMillion,
        BigDecimal outputPerMillion,
        BigDecimal cacheReadMultiplier,
        long longPromptAbove,
        ModelPrice longPromptPrice) {

    // region prices
    public static final ModelPrice OPUS_5_6 = flat("claude-opus-5-6", "4.00", "20.00", "0.05");
    public static final ModelPrice SONNET_5_6 = flat("claude-sonnet-5-6", "2.00", "10.00", "0.05");
    /** Claude Haiku 5.5 costs more per token when a prompt is over 100,000 tokens. */
    public static final ModelPrice HAIKU_5_5 = new ModelPrice("claude-haiku-5-5",
            new BigDecimal("0.10"), new BigDecimal("0.50"), new BigDecimal("0.10"),
            100_000, flat("claude-haiku-5-5", "0.50", "2.50", "0.10"));
    // endregion prices

    static ModelPrice flat(String model, String input, String output, String cacheReadMultiplier) {
        return new ModelPrice(model, new BigDecimal(input), new BigDecimal(output),
                new BigDecimal(cacheReadMultiplier), Long.MAX_VALUE, null);
    }

    /** The prices that apply to one request, which depend on its prompt length for some models. */
    ModelPrice forPromptOf(long promptTokens) {
        return promptTokens > longPromptAbove ? longPromptPrice : this;
    }
}
