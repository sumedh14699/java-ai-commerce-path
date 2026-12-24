package dev.commercepath.ai.springai;

import dev.commercepath.ai.basics.CallUsage;
import dev.commercepath.ai.basics.CostMeter;
import dev.commercepath.ai.basics.DailySpendLimit;
import dev.commercepath.ai.basics.ModelPrice;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.core.Ordered;

/**
 * Refuses calls once the day's spending reaches a limit, and adds each call's cost to the day. It covers
 * call() only; a streaming call would need a StreamAdvisor as well.
 */
// region advisor
public final class SpendGuardAdvisor implements CallAdvisor {

    private final DailySpendLimit limit;
    private final ModelPrice price;

    public SpendGuardAdvisor(DailySpendLimit limit, ModelPrice price) {
        this.limit = limit;
        this.price = price;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        limit.check();                                   // before any tokens are spent
        ChatClientResponse response = chain.nextCall(request);
        Usage usage = response.chatResponse().getMetadata().getUsage();
        // Every prompt token is priced as uncached input: an overestimate when the cache helps, which is the
        // safe side for a limit.
        limit.record(CostMeter.cost(price, CallUsage.of(orZero(usage.getPromptTokens()),
                orZero(usage.getCompletionTokens()))));
        return response;
    }

    private static long orZero(Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

    @Override
    public String getName() {
        return "spend-guard";
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE; // outside every other advisor, so it sees the whole exchange
    }
}
// endregion advisor
