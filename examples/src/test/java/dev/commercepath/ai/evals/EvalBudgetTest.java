package dev.commercepath.ai.evals;

import static dev.commercepath.ai.FakeAnthropicServer.textBlock;
import static dev.commercepath.ai.FakeAnthropicServer.thinkingBlock;
import static dev.commercepath.ai.FakeAnthropicServer.toolUseBlock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.basics.ModelPrice;
import dev.commercepath.ai.springai.ClaudeModels;
import dev.commercepath.ai.springai.ScriptedChatModel;
import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;

class EvalBudgetTest {

    final FakeAnthropicServer api = FakeAnthropicServer.start();

    @AfterEach
    void stop() {
        api.close();
    }

    /** Three rounds: search, check stock, answer. The fake server reports 900 tokens in and 60 out for each. */
    static void scriptThreeRounds(FakeAnthropicServer api) {
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"), toolUseBlock("toolu_1", "searchProducts",
                        Map.of("query", "running shoes", "maxPriceRupees", 4000, "size", "9"))))
                .thenReplying("tool_use", List.of(thinkingBlock("sig-2"), toolUseBlock("toolu_2", "checkStock",
                        Map.of("sku", "TR-2", "size", "9"))))
                .thenReplying("end_turn", List.of(thinkingBlock("sig-3"), textBlock("The Trail Runner 2 is ₹3,499.")));
    }

    static ChatClient client(FakeAnthropicServer api, Advisor limit) {
        return ChatClient.builder(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5)))
                .defaultAdvisors(limit)
                .build();
    }

    // region budget-test
    @Test
    void theLimitIsCheckedBeforeEveryRoundOfAToolLoop() {
        scriptThreeRounds(api);
        EvalBudget budget = new EvalBudget(new BigDecimal("0.009"), ModelPrice.OPUS_5_6);   // $0.0048 a round

        assertThatThrownBy(() -> client(api, budget).prompt("Running shoes under ₹4,000, size 9")
                .tools(new ShopTools(Shop.withSampleCatalogue())).call().content())
                .isInstanceOf(EvalBudget.BudgetReached.class)
                .hasMessage("The eval run spent $0.009600 of its $0.009 limit");

        assertThat(api.requests()).hasSize(2);       // the third round was never sent
        assertThat(budget.rounds()).isEqualTo(2);
    }

    @Test
    void eachRoundIsPricedWithTheModelTheRunIsFor() {
        ScriptedChatModel model = new ScriptedChatModel().answers("ok");     // the response names Opus 5.6
        EvalBudget budget = new EvalBudget(new BigDecimal("1.00"), ModelPrice.HAIKU_5_5);

        ChatClient.builder(model).defaultAdvisors(budget).build().prompt("hi").call().content();

        // 900 tokens at $0.10 and 60 at $0.50 a million: Haiku's prices, whatever the response says.
        assertThat(budget.spentUsd()).isEqualByComparingTo("0.000120");
    }
    // endregion budget-test

    @Test
    void anExhaustedBudgetRefusesBeforeTheModelIsCalled() {
        ScriptedChatModel model = new ScriptedChatModel().answers("ok");
        EvalBudget budget = new EvalBudget(BigDecimal.ZERO, ModelPrice.OPUS_5_6);

        assertThat(budget.exhausted()).isTrue();
        assertThatThrownBy(() -> ChatClient.builder(model).defaultAdvisors(budget).build().prompt("hi").call()
                .content()).isInstanceOf(EvalBudget.BudgetReached.class);
        assertThat(model.prompts).isEmpty();
    }
}
