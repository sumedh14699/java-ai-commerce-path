package dev.commercepath.capstone.agent;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;

/**
 * Decides every call of a reply that paused for the customer's answer. A yes runs the order calls, which all
 * confirm the one checkout the customer saw, and nothing else from that reply.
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

    /** One decision for each call of the paused reply, in the reply's order. */
    public static ToolCallDecisions decide(AssistantMessage reply,
            boolean approved) {
        List<ToolCall> calls = reply.getToolCalls();
        List<String> keys = ToolCallDecisions.toolCallKeys(reply); // same order
        List<ToolCallDecision> decisions = new ArrayList<>();
        for (int i = 0; i < calls.size(); i++) {
            String key = keys.get(i);
            if (!calls.get(i).name().equals(ORDER_TOOL)) {
                decisions.add(ToolCallDecision.deny(key, NOT_RUN));
            } else if (approved) { // every order call confirms the one checkout
                decisions.add(ToolCallDecision.allow(key));
            } else {
                decisions.add(ToolCallDecision.deny(key, DECLINED));
            }
        }
        return new ToolCallDecisions(decisions);
    }
    // endregion gate
}
