package dev.commercepath.ai.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;

class OfferedToolsOnlyTest {

    final Shop shop = Shop.withSampleCatalogue();

    /** A reply from the model that asks for these calls, in this order. */
    static ChatResponse replyCalling(ToolCall... calls) {
        return new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().content("").toolCalls(List.of(calls)).build())));
    }

    static Prompt offering(ToolCallback[] tools) {
        return new Prompt(List.of(new UserMessage("Add the Trail Runner 2 in UK 9")),
                ToolCallingChatOptions.builder()
                        .toolCallbacks(tools)
                        .toolContext(Map.of(ShopTools.CUSTOMER_ID, "c-1"))
                        .build());
    }

    static final ToolCall ADD = new ToolCall("toolu_1", "function", "addToCart",
            "{\"sku\": \"TR-2\", \"size\": \"9\", \"quantity\": 1}");
    static final ToolCall REVIEWS = new ToolCall("toolu_2", "function", "readReviews", "{\"sku\": \"TR-2\"}");

    // region allowlist-test
    @Test
    void pickTakesToolsByNameAndRefusesANameThatIsNotThere() {
        ToolCallback[] picked = OfferedToolsOnly.pick(List.of("checkStock", "searchProducts"), new ShopTools(shop));
        assertThat(Arrays.stream(picked).map(t -> t.getToolDefinition().name()))
                .containsExactly("checkStock", "searchProducts");

        assertThatThrownBy(() -> OfferedToolsOnly.pick(List.of("searchProduct"), new ShopTools(shop)))
                .hasMessage("No tool is named searchProduct; there are "
                        + "[addToCart, checkStock, placeOrder, searchProducts]");
    }

    @Test
    void aReplyWithOneToolThatWasNotOfferedRunsNothing() {
        ToolCallingManager manager = new OfferedToolsOnly(ToolCallingManager.builder().build());
        Prompt prompt = offering(OfferedToolsOnly.pick(List.of("addToCart"), new ShopTools(shop)));

        assertThatThrownBy(() -> manager.executeToolCalls(prompt, replyCalling(ADD, REVIEWS)))
                .isInstanceOf(OfferedToolsOnly.NotOffered.class)
                .hasMessage("The model asked for readReviews, which this request does not offer");
        // addToCart came first, and still did not run.
        assertThat(shop.cart("c-1").lines()).isEmpty();
    }
    // endregion allowlist-test

    @Test
    void aReplyWithOfferedToolsRunsAsBefore() {
        ToolCallingManager manager = new OfferedToolsOnly(ToolCallingManager.builder().build());
        Prompt prompt = offering(OfferedToolsOnly.pick(List.of("addToCart"), new ShopTools(shop)));

        manager.executeToolCalls(prompt, replyCalling(ADD));

        assertThat(shop.cart("c-1").totalRupees()).isEqualTo(3_499);
    }
}
