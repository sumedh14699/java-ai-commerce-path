package dev.commercepath.capstone.agent;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;

/**
 * Decides every call of a reply that paused for the customer's answer. A yes runs the one order call, and nothing
 * else from that reply.
 */
public final class OrderApproval {

    private OrderApproval() {
    }

    // region gate
    public static final String ORDER_TOOL = "placeOrder";

    static final String NOT_RUN = "Not run: this reply was waiting for the"
            + " customer's answer about an order. Ask for this on its own.";
    static final String DECLINED =
            "The customer did not approve the order. Nothing was ordered.";
    static final String TWO_ORDERS = "Not run: the reply asked to order more"
            + " than once. Nothing was ordered.";

    /** One decision for each call of the paused reply, in the reply's order. */
    public static ToolCallDecisions decide(AssistantMessage reply,
            boolean approved) {
        List<ToolCall> calls = reply.getToolCalls();
        List<String> keys = ToolCallDecisions.toolCallKeys(reply); // same order
        long orders = calls.stream()
                .filter(c -> c.name().equals(ORDER_TOOL)).count();
        List<ToolCallDecision> decisions = new ArrayList<>();
        for (int i = 0; i < calls.size(); i++) {
            String key = keys.get(i);
            if (!calls.get(i).name().equals(ORDER_TOOL)) {
                decisions.add(ToolCallDecision.deny(key, NOT_RUN));
            } else if (!approved) {
                decisions.add(ToolCallDecision.deny(key, DECLINED));
            } else if (orders > 1) {
                decisions.add(ToolCallDecision.deny(key, TWO_ORDERS));
            } else {
                decisions.add(ToolCallDecision.allow(key));
            }
        }
        return new ToolCallDecisions(decisions);
    }
    // endregion gate
}
