package dev.commercepath.ai.tools;

import static dev.commercepath.ai.FakeAnthropicServer.textBlock;
import static dev.commercepath.ai.FakeAnthropicServer.thinkingBlock;
import static dev.commercepath.ai.FakeAnthropicServer.toolUseBlock;
import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.FakeAnthropicServer.Request;
import dev.commercepath.ai.springai.ClaudeModels;
import dev.commercepath.ai.tools.ShoppingAssistant.Turn;
import dev.commercepath.ai.tools.ShoppingAssistant.Turn.Answer;
import dev.commercepath.ai.tools.ShoppingAssistant.Turn.NeedsApproval;
import dev.commercepath.ai.tools.ShoppingAssistant.Turn.Stopped;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * The real Spring AI Anthropic client talks to a local fake of the Messages API. The fake's replies are scripted,
 * so these tests check what goes over the wire and what the shop does, not how well Claude chooses its tools.
 */
class ShoppingAssistantTest {

    final Shop shop = Shop.withSampleCatalogue();
    final FakeAnthropicServer api = FakeAnthropicServer.start();
    final ShoppingAssistant assistant =
            new ShoppingAssistant(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5)), shop);

    @AfterEach
    void stop() {
        api.close();
    }

    static JsonNode messages(Request request) {
        return request.body().path("messages");
    }

    /** The model adds a pair to the cart, then asks to place the order. */
    void scriptAnOrder() {
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"),
                        toolUseBlock("toolu_1", "addToCart", Map.of("sku", "TR-2", "size", "9", "quantity", 1))))
                .thenReplying("tool_use", List.of(thinkingBlock("sig-2"), toolUseBlock("toolu_2", "placeOrder", Map.of())));
    }

    NeedsApproval pausedOrder() {
        scriptAnOrder();
        return (NeedsApproval) assistant.ask("c-1", "Order the Trail Runner 2 in UK 9");
    }

    // region loop-test
    @Test
    void eachRoundSendsTheReplyBackAsItCameWithTheSameSystemAndTools() {
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"), toolUseBlock("toolu_1", "searchProducts",
                        Map.of("query", "running shoes", "maxPriceRupees", 4000, "size", "9"))))
                .thenReplying("end_turn", List.of(thinkingBlock("sig-2"), textBlock("The Trail Runner 2 is ₹3,499.")));

        Turn turn = assistant.ask("c-1", "Running shoes under ₹4,000, size 9");

        assertThat(turn).isEqualTo(new Answer("The Trail Runner 2 is ₹3,499."));
        List<Request> sent = api.requests();
        assertThat(sent).hasSize(2);
        JsonNode first = sent.get(0).body();
        JsonNode second = sent.get(1).body();
        assertThat(second.path("system")).isEqualTo(first.path("system"));
        assertThat(second.path("tools")).isEqualTo(first.path("tools"));

        JsonNode reply = messages(sent.get(1)).get(1).path("content");   // the model's first reply, sent back
        assertThat(reply.get(0).path("type").asString()).isEqualTo("thinking");
        assertThat(reply.get(0).path("signature").asString()).isEqualTo("sig-1");
        assertThat(reply.get(1).path("id").asString()).isEqualTo("toolu_1");
        JsonNode result = messages(sent.get(1)).get(2).path("content").get(0);
        assertThat(result.path("type").asString()).isEqualTo("tool_result");
        assertThat(result.path("tool_use_id").asString()).isEqualTo("toolu_1");
        assertThat(result.path("content").asString()).contains("\"sku\":\"TR-2\"").contains("\"priceRupees\":3499");

        assertThat(sent).allSatisfy(request -> assertThat(request.rawBody()).doesNotContain("c-1")); // tool context
    }
    // endregion loop-test

    // region approval-test
    @Test
    void theOrderWaitsForTheCustomerAndTheResumedRequestKeepsEveryRound() {
        NeedsApproval approval = pausedOrder();

        assertThat(approval.summary()).isEqualTo("1 x Trail Runner 2, UK 9, ₹3,499. Total ₹3,499");
        assertThat(shop.orders()).isEmpty();
        assertThat(api.requests()).hasSize(2);

        api.thenReplying("end_turn", List.of(thinkingBlock("sig-3"), textBlock("Your order is placed.")));
        Turn done = assistant.decide("c-1", approval.approvalId(), true);

        assertThat(done).isEqualTo(new Answer("Your order is placed."));
        assertThat(shop.orders()).singleElement().extracting(Shop.Order::totalRupees).isEqualTo(3_499L);

        JsonNode before = messages(api.requests().get(1));
        JsonNode after = messages(api.requests().get(2));
        assertThat(after.size()).isEqualTo(before.size() + 2);          // the paused reply and its result
        for (int i = 0; i < before.size(); i++) {
            assertThat(after.get(i)).isEqualTo(before.get(i));          // nothing earlier changed or went missing
        }
        assertThat(after.get(before.size()).path("content").get(0).path("signature").asString()).isEqualTo("sig-2");
        assertThat(after.get(before.size() + 1).toString()).contains("toolu_2").contains("O-1001");
    }
    // endregion approval-test

    // region decision-tests
    @Test
    void aDeniedOrderIsNotPlacedAndTheModelIsTold() {
        NeedsApproval approval = pausedOrder();
        api.thenReplying("end_turn", List.of(textBlock("Fine, nothing was ordered.")));

        assertThat(assistant.decide("c-1", approval.approvalId(), false))
                .isEqualTo(new Answer("Fine, nothing was ordered."));
        assertThat(shop.orders()).isEmpty();
        assertThat(api.requests().get(2).rawBody()).contains("The customer did not approve the order.");
    }

    @Test
    void anApprovalWorksOnceSoAReplayedRequestPlacesNoSecondOrder() {
        NeedsApproval approval = pausedOrder();
        api.thenReplying("end_turn", List.of(textBlock("Ordered.")));

        assistant.decide("c-1", approval.approvalId(), true);
        Turn again = assistant.decide("c-1", approval.approvalId(), true);

        assertThat(again).isEqualTo(new Stopped("there is no open approval with that id for this customer"));
        assertThat(shop.orders()).hasSize(1);
    }

    @Test
    void anotherCustomerCannotApproveTheOrder() {
        NeedsApproval approval = pausedOrder();

        assertThat(assistant.decide("c-2", approval.approvalId(), true)).isInstanceOf(Stopped.class);
        assertThat(shop.orders()).isEmpty();

        api.thenReplying("end_turn", List.of(textBlock("Ordered.")));
        assertThat(assistant.decide("c-1", approval.approvalId(), true)).isEqualTo(new Answer("Ordered."));
    }

    @Test
    void aPriceChangeBetweenThePauseAndTheApprovalStopsTheOrder() {
        NeedsApproval approval = pausedOrder();
        shop.changePrice("TR-2", 3_999);
        api.thenReplying("end_turn", List.of(textBlock("The price went up, so nothing was ordered.")));

        assistant.decide("c-1", approval.approvalId(), true);

        assertThat(shop.orders()).isEmpty();
        assertThat(api.requests().get(2).rawBody())
                .contains("Error: The total changed from ₹3,499 to ₹3,999 after the customer approved it.");
    }

    @Test
    void aNewQuestionCancelsAnOpenApproval() {
        NeedsApproval approval = pausedOrder();
        api.thenReplying("end_turn", List.of(textBlock("Here are some walking shoes.")));
        assistant.ask("c-1", "Actually, show me walking shoes");

        assertThat(assistant.decide("c-1", approval.approvalId(), true)).isInstanceOf(Stopped.class);
        assertThat(shop.orders()).isEmpty();
    }
    // endregion decision-tests

    // region limit-test
    @Test
    void aModelThatKeepsCallingOneToolIsStopped() {
        for (int i = 1; i <= 6; i++) {
            api.thenReplying("tool_use", List.of(toolUseBlock("toolu_" + i, "searchProducts", Map.of("query", "shoes"))));
        }

        Turn turn = assistant.ask("c-1", "Find me shoes");

        assertThat(turn).isEqualTo(new Stopped("too many tool calls in one turn (limit 5)"));
        assertThat(api.requests()).hasSize(6);
    }
    // endregion limit-test

    @Test
    void anAnswerCutOffByTheTokenLimitIsNotShown() {
        api.thenReplying("max_tokens", List.of(thinkingBlock("sig-1")));

        assertThat(assistant.ask("c-1", "Find me shoes")).isEqualTo(new Stopped("the model did not finish"));
    }
}
