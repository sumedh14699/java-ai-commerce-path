package dev.commercepath.ai.tools;

import static dev.commercepath.ai.FakeAnthropicServer.textBlock;
import static dev.commercepath.ai.FakeAnthropicServer.thinkingBlock;
import static dev.commercepath.ai.FakeAnthropicServer.toolUseBlock;
import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.springai.ClaudeModels;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import tools.jackson.databind.JsonNode;

/** Mistakes that run without an error. Each uses Spring AI's own tool loop, as most examples do. */
class ToolsPitfallsTest {

    final Shop shop = Shop.withSampleCatalogue();
    final FakeAnthropicServer api = FakeAnthropicServer.start();
    final ChatModel model = ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5));
    final Map<String, Object> customer = Map.of(ShopTools.CUSTOMER_ID, "c-1");

    @AfterEach
    void stop() {
        api.close();
    }

    // region error-leak
    static class StockTools {

        @Tool(description = "Check how many pairs are in stock")
        int checkStock(String sku) {
            throw new IllegalStateException("Connection to stock-db.internal:5432 refused for user shop_rw");
        }
    }

    @Test
    void byDefaultAToolsExceptionMessageGoesToTheModel() {
        api.thenReplying("tool_use", List.of(toolUseBlock("toolu_1", "checkStock", Map.of("sku", "TR-2"))))
                .thenReplying("end_turn", List.of(textBlock("Sorry, I could not check.")));

        ChatClient.create(model).prompt().user("Is TR-2 in stock?").tools(new StockTools()).call().content();

        JsonNode result = api.requests().get(1).body().path("messages").get(2).path("content").get(0);
        assertThat(result.path("content").asString())
                .isEqualTo("Connection to stock-db.internal:5432 refused for user shop_rw");
        assertThat(result.has("is_error")).isFalse(); // and nothing marks it as an error
    }
    // endregion error-leak

    // region silent-pause
    @Test
    void theBuiltInLoopPausesWithoutSayingSo() {
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"), toolUseBlock("toolu_1", "placeOrder", Map.of())));

        String text = ChatClient.create(model).prompt().user("Order my cart")
                .tools(new ShopTools(shop)).toolContext(customer).call().content();

        assertThat(text).isNullOrEmpty();  // looks like a blank answer; the order is waiting for a decision
        assertThat(shop.orders()).isEmpty();
        assertThat(api.requests()).hasSize(1);
    }
    // endregion silent-pause

    // region lost-rounds
    @Test
    void resumingFromThePausedReplyAloneDropsTheEarlierRoundsOfTheTurn() {
        ToolCallingManager manager = ToolCallingManager.builder().build();
        ToolCallback[] tools = ToolCallbacks.from(new ShopTools(shop));
        ChatClient chat = ChatClient.builder(model)
                .defaultAdvisors(ToolCallingAdvisor.builder().toolCallingManager(manager).build())
                .defaultTools((Object[]) tools)
                .build();
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"),
                        toolUseBlock("toolu_1", "addToCart", Map.of("sku", "TR-2", "size", "9", "quantity", 1))))
                .thenReplying("tool_use", List.of(thinkingBlock("sig-2"), toolUseBlock("toolu_2", "placeOrder", Map.of())))
                .thenReplying("end_turn", List.of(textBlock("Ordered.")));

        // As in the Spring AI docs: the application keeps the conversation and resumes from the paused reply.
        List<Message> conversation = List.of(new UserMessage("Order the Trail Runner 2 in UK 9"));
        ChatResponse paused = chat.prompt().messages(conversation).toolContext(customer).call().chatResponse();
        assertThat(ToolCallDecisions.awaitingDecision(paused)).containsExactly("toolu_2");

        ToolCallingChatOptions options = ToolCallingChatOptions.builder().toolCallbacks(tools)
                .toolContext(Map.of(ShopTools.CUSTOMER_ID, "c-1", ShopTools.APPROVED_TOTAL, 3_499L)).build();
        ToolExecutionResult result = manager.executeToolCalls(new Prompt(conversation, options), paused,
                ToolCallDecisions.of(ToolCallDecision.allow("toolu_2")));
        chat.prompt().messages(result.conversationHistory()).call().content();

        String resumed = api.requests().get(2).rawBody();
        assertThat(resumed).contains("sig-2")         // the paused reply's thinking block is sent back
                .doesNotContain("sig-1")              // but the round before it is gone
                .doesNotContain("toolu_1");
    }
    // endregion lost-rounds
}
