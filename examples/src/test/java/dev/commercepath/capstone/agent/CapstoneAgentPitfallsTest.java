package dev.commercepath.capstone.agent;

import static dev.commercepath.capstone.agent.OrderApprovalTest.ADD_FIVE;
import static dev.commercepath.capstone.agent.OrderApprovalTest.ORDER;
import static dev.commercepath.capstone.agent.OrderApprovalTest.reply;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.support.ToolCallbacks;

/** Mistakes around the order step, each shown against the real Spring AI 2.1.1 code. */
class CapstoneAgentPitfallsTest {

    final Shop shop = Shop.withSampleCatalogue();
    final ToolCallingManager manager = ToolCallingManager.builder().build();

    /** The tool calling lesson's tools: its placeOrder checks only the approved total. */
    void resumeWithLessonTools(AssistantMessage paused, ToolCallDecisions decisions) {
        Prompt prompt = new Prompt(List.of(new UserMessage("Order my cart")),
                ToolCallingChatOptions.builder()
                        .toolCallbacks(ToolCallbacks.from(new ShopTools(shop)))
                        .toolContext(Map.of(ShopTools.CUSTOMER_ID, "c-1",
                                ShopTools.APPROVED_TOTAL, 3_499L))
                        .build());
        manager.executeToolCalls(prompt, new ChatResponse(List.of(new Generation(paused))),
                decisions);
    }

    // region every-call
    @Test
    void decidingOnlyTheOrderIsRefusedAndRunsNothing() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        AssistantMessage paused = reply(ADD_FIVE, ORDER);
        ToolCallDecisions onlyTheOrder =
                ToolCallDecisions.of(ToolCallDecision.allow("toolu_2"));

        assertThatThrownBy(() -> resumeWithLessonTools(paused, onlyTheOrder))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(shop.orders()).isEmpty();
    }
    // endregion every-call

    // region replay
    @Test
    void anApprovalOfATotalCanBeUsedTwice() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        AssistantMessage paused = reply(ORDER);
        ToolCallDecisions yes = OrderApproval.decide(paused, true);
        resumeWithLessonTools(paused, yes);                 // O-1001, as approved

        // Days later the customer fills the same cart, to decide on it later.
        shop.addToCart("c-1", "TR-2", "9", 1);
        // A retried request, or a stored answer sent again, resumes the old turn.
        resumeWithLessonTools(paused, yes);

        // The total matches the old approval, so the shop orders again.
        assertThat(shop.orders()).extracting(Shop.Order::id)
                .containsExactly("O-1001", "O-1002");
    }
    // endregion replay
}
