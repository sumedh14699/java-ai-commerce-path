package dev.commercepath.capstone.agent;

import dev.commercepath.ai.security.OfferedToolsOnly;
import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;

/**
 * The agent's one tool that leads to an order. Calling it only pauses the turn: the server prepares a checkout and
 * the customer answers in the shop's own app. The tool runs only when the turn resumes after a yes.
 */
public final class OrderTools {

    /** Put in the tool context by the server, only after the customer confirmed this checkout. */
    public static final String CHECKOUT_ID = "checkoutId";

    private final Checkouts checkouts;
    private final Clock clock;

    public OrderTools(Checkouts checkouts, Clock clock) {
        this.checkouts = checkouts;
        this.clock = clock;
    }

    // region tool-set
    /** All the agent may call: reading, the cart, and an order that waits. */
    public static ToolCallback[] toolSet(Shop shop, Checkouts checkouts,
            Clock clock) {
        ToolCallback[] shopTools = OfferedToolsOnly.pick(  // not its placeOrder
                List.of("searchProducts", "checkStock", "addToCart"),
                new ShopTools(shop));
        ToolCallback[] order = ToolCallbacks.from(new OrderTools(checkouts, clock));
        return Stream.concat(Arrays.stream(shopTools), Arrays.stream(order))
                .toArray(ToolCallback[]::new);
    }
    // endregion tool-set

    // region order-tool
    @Tool(description = "Order the customer's cart. Call it only when the "
            + "customer asks to order. The shop shows the customer the exact "
            + "lines and total and waits for their answer.",
            requiresConfirmation = true)
    public Checkouts.Order placeOrder(ToolContext context) {
        Map<String, Object> values = context.getContext();
        Object checkoutId = values.get(CHECKOUT_ID); // never from the model
        Object customerId = values.get(ShopTools.CUSTOMER_ID);
        if (!(checkoutId instanceof String id)
                || !(customerId instanceof String customer)) {
            throw new IllegalStateException(
                    "placeOrder ran without a confirmed checkout");
        }
        return checkouts.confirm(id, customer, clock.instant());
    }
    // endregion order-tool
}
