package dev.commercepath.ai.evals;

import dev.commercepath.ai.basics.CallUsage;
import dev.commercepath.ai.basics.CostMeter;
import dev.commercepath.ai.basics.ModelPrice;
import java.math.BigDecimal;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;

/**
 * A spending limit for one eval run. It sits inside the tool loop, so it is checked before every model round,
 * and it prices each round with the model the run is for, not the model a response names.
 */
// region budget
public final class EvalBudget implements CallAdvisor {

    /** Thrown before a model round once the run has spent its limit. */
    public static final class BudgetReached extends RuntimeException {

        private static final long serialVersionUID = 1L;

        BudgetReached(BigDecimal spent, BigDecimal limit) {
            super("The eval run spent $" + spent + " of its $" + limit + " limit");
        }
    }

    private final BigDecimal limitUsd;
    private final ModelPrice price;
    private BigDecimal spent = BigDecimal.ZERO;
    private int rounds;

    public EvalBudget(BigDecimal limitUsd, ModelPrice price) {
        this.limitUsd = limitUsd;
        this.price = price;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        synchronized (this) {
            if (exhausted()) {
                throw new BudgetReached(spent, limitUsd);
            }
        }
        ChatClientResponse response = chain.nextCall(request);
        Usage usage = response.chatResponse() == null ? null : response.chatResponse().getMetadata().getUsage();
        long in = usage == null || usage.getPromptTokens() == null ? 0 : usage.getPromptTokens();
        long out = usage == null || usage.getCompletionTokens() == null ? 0 : usage.getCompletionTokens();
        synchronized (this) {
            spent = spent.add(CostMeter.cost(price, CallUsage.of(in, out)));
            rounds++;
        }
        return response;
    }

    /** After the tool calling advisor, so this runs once for each round of the tool loop. */
    @Override
    public int getOrder() {
        return ToolCallingAdvisor.DEFAULT_ORDER + 1;
    }
    // endregion budget

    @Override
    public String getName() {
        return "eval-budget";
    }

    public synchronized boolean exhausted() {
        return spent.compareTo(limitUsd) >= 0;
    }

    public synchronized BigDecimal spentUsd() {
        return spent;
    }

    public synchronized int rounds() {
        return rounds;
    }

    public ModelPrice price() {
        return price;
    }
}
