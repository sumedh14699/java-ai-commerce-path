package dev.commercepath.capstone.agent;

import static dev.commercepath.capstone.agent.OrderApprovalTest.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import dev.commercepath.capstone.api.DeliveryPromise;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

class OrderToolsTest {

    final Shop shop = Shop.withSampleCatalogue();
    final Checkouts checkouts = new Checkouts(shop, Duration.ofMinutes(15));
    final Clock clock = Clock.fixed(NOW, DeliveryPromise.INDIA);

    // region tool-set-test
    @Test
    void theAgentGetsFourToolsAndOnlyTheOrderWaits() {
        ToolCallback[] tools = OrderTools.toolSet(shop, checkouts, clock);

        assertThat(Arrays.stream(tools).map(t -> t.getToolDefinition().name()))
                .containsExactly("searchProducts", "checkStock", "addToCart",
                        "placeOrder");
        assertThat(Arrays.stream(tools)
                .filter(t -> t.getToolMetadata().requiresConfirmation())
                .map(t -> t.getToolDefinition().name()))
                .containsExactly("placeOrder");
    }
    // endregion tool-set-test

    @Test
    void theOrderToolRefusesToRunWithoutAConfirmedCheckout() {
        OrderTools tools = new OrderTools(checkouts, clock);
        ToolContext noCheckout = new ToolContext(Map.of(ShopTools.CUSTOMER_ID, "c-1"));

        assertThatThrownBy(() -> tools.placeOrder(noCheckout))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("placeOrder ran without a confirmed checkout");
    }

    @Test
    void theOrderToolConfirmsTheCheckoutFromTheContext() {
        shop.addToCart("c-1", "TR-2", "9", 1);
        String id = checkouts.prepare("c-1", NOW).id();
        ToolContext confirmed = new ToolContext(Map.of(ShopTools.CUSTOMER_ID, "c-1",
                OrderTools.CHECKOUT_ID, id));

        Checkouts.Order order = new OrderTools(checkouts, clock).placeOrder(confirmed);

        assertThat(order.checkoutId()).isEqualTo(id);
        assertThat(order.totalRupees()).isEqualTo(3_499);
    }
}
