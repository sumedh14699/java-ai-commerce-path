package dev.commercepath.capstone.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import dev.commercepath.capstone.api.DeliveryPromise;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallConfirmationRequiredException;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;

class OrderApprovalTest {

    /** Thursday 24 December 2026, 10:00 in India. */
    static final Instant NOW = LocalDateTime.parse("2026-12-24T10:00")
            .atZone(DeliveryPromise.INDIA).toInstant();

    final Shop shop = Shop.withSampleCatalogue();
    final Checkouts checkouts = new Checkouts(shop, Duration.ofMinutes(15));
    final ToolCallback[] tools = OrderTools.toolSet(shop, checkouts,
            Clock.fixed(NOW, DeliveryPromise.INDIA));
    final ToolCallingManager manager = ToolCallingManager.builder().build();

    // region replies
    static final ToolCall ADD_FIVE = new ToolCall("toolu_1", "function",
            "addToCart", "{\"sku\": \"RG-5\", \"size\": \"8\", \"quantity\": 5}");
    static final ToolCall ORDER =
            new ToolCall("toolu_2", "function", "placeOrder", "{}");
    static final ToolCall ORDER_AGAIN =
            new ToolCall("toolu_3", "function", "placeOrder", "{}");

    /** A reply from the model that asks for these calls, in this order. */
    static AssistantMessage reply(ToolCall... calls) {
        return AssistantMessage.builder().content("")
                .toolCalls(List.of(calls)).build();
    }
    // endregion replies

    Prompt asked(Map<String, Object> context) {
        return new Prompt(List.of(new UserMessage("Order my cart")),
                ToolCallingChatOptions.builder().toolCallbacks(tools).toolContext(context).build());
    }

    // region answer
    /** The customer answered in the app: resume the stored reply. */
    List<ToolResponse> answer(AssistantMessage paused, String checkoutId,
            boolean yes) {
        Prompt prompt = asked(Map.of(ShopTools.CUSTOMER_ID, "c-1",
                OrderTools.CHECKOUT_ID, checkoutId));
        ChatResponse reply = new ChatResponse(List.of(new Generation(paused)));
        List<Message> history = manager
                .executeToolCalls(prompt, reply, OrderApproval.decide(paused, yes))
                .conversationHistory();
        return ((ToolResponseMessage) history.getLast()).getResponses();
    }
    // endregion answer

    @BeforeEach
    void aCartWithOnePair() {
        shop.addToCart("c-1", "TR-2", "9", 1); // 1 x Trail Runner 2, UK 9: ₹3,499
    }

    // region pause-test
    @Test
    void askingToOrderPausesTheWholeReply() {
        Prompt prompt = asked(Map.of(ShopTools.CUSTOMER_ID, "c-1"));
        ChatResponse reply = new ChatResponse(
                List.of(new Generation(reply(ADD_FIVE, ORDER))));

        assertThatThrownBy(() -> manager.executeToolCalls(prompt, reply))
                .isInstanceOf(ToolCallConfirmationRequiredException.class);

        // Nothing ran. The server now freezes the cart, and the app shows it.
        assertThat(shop.cart("c-1").totalRupees()).isEqualTo(3_499);
        Checkouts.Checkout shown = checkouts.prepare("c-1", NOW);
        assertThat(shown.describe())
                .isEqualTo("1 x Trail Runner 2, UK 9, ₹3,499. Total ₹3,499");
    }
    // endregion pause-test

    // region approve-test
    @Test
    void aYesRunsTheOrderAndNothingElseFromThatReply() {
        AssistantMessage paused = reply(ADD_FIVE, ORDER);
        Checkouts.Checkout shown = checkouts.prepare("c-1", NOW);

        // The confirm endpoint confirms first, then resumes the stored reply.
        checkouts.confirm(shown.id(), "c-1", NOW);
        List<ToolResponse> results = answer(paused, shown.id(), true);

        assertThat(checkouts.orders()).singleElement().satisfies(order -> {
            assertThat(order.id()).isEqualTo("O-1001");
            assertThat(order.lines()).isEqualTo(shown.lines());
            assertThat(order.totalRupees()).isEqualTo(3_499);
        });
        assertThat(shop.cart("c-1").lines()).extracting(Shop.CartLine::sku)
                .containsExactly("TR-2"); // the Road Glide 5 never joined
        assertThat(results).extracting(ToolResponse::name)
                .containsExactly("addToCart", "placeOrder");
        assertThat(results.get(0).responseData()).isEqualTo(OrderApproval.NOT_RUN);
        assertThat(results.get(1).responseData()).contains("\"id\":\"O-1001\"");
    }

    @Test
    void aReplyThatOrdersTwiceStillOrdersOnce() {
        AssistantMessage paused = reply(ORDER, ORDER_AGAIN);
        Checkouts.Checkout shown = checkouts.prepare("c-1", NOW);

        checkouts.confirm(shown.id(), "c-1", NOW);
        List<ToolResponse> results = answer(paused, shown.id(), true);

        assertThat(checkouts.orders()).hasSize(1); // both confirm one checkout
        assertThat(results).extracting(ToolResponse::responseData)
                .allSatisfy(data -> assertThat(data).contains("\"id\":\"O-1001\""));
    }

    @Test
    void aNoRunsNoCallOfTheReply() {
        AssistantMessage paused = reply(ADD_FIVE, ORDER);
        Checkouts.Checkout shown = checkouts.prepare("c-1", NOW);

        checkouts.decline(shown.id(), "c-1");
        List<ToolResponse> results = answer(paused, shown.id(), false);

        assertThat(checkouts.orders()).isEmpty();
        assertThat(shop.cart("c-1").totalRupees()).isEqualTo(3_499); // unchanged
        assertThat(results).extracting(ToolResponse::responseData)
                .containsExactly(OrderApproval.NOT_RUN, OrderApproval.DECLINED);
    }
    // endregion approve-test
}
