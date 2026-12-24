package dev.commercepath.ai.basics;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** What model calls cost, in US dollars. */
public final class CostMeter {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    // region cost
    /** The cost of one call. Each request is priced on its own prompt length. */
    public static BigDecimal cost(ModelPrice price, CallUsage usage) {
        ModelPrice p = price.forPromptOf(usage.promptTokens());
        BigDecimal input = p.inputPerMillion().multiply(BigDecimal.valueOf(usage.inputTokens()));
        BigDecimal cacheReads = p.inputPerMillion().multiply(p.cacheReadMultiplier())
                .multiply(BigDecimal.valueOf(usage.cacheReadTokens()));
        BigDecimal output = p.outputPerMillion().multiply(BigDecimal.valueOf(usage.outputTokens()));
        return input.add(cacheReads).add(output).divide(MILLION, 6, RoundingMode.HALF_UP);
    }

    /** A day's cost when every request looks like the typical one. */
    public static BigDecimal perDay(ModelPrice price, CallUsage typicalRequest, long requestsPerDay) {
        return cost(price, typicalRequest).multiply(BigDecimal.valueOf(requestsPerDay));
    }
    // endregion cost

    private CostMeter() {
    }
}
