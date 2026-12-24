package dev.commercepath.ai.basics;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Chooses how much of a conversation to send. The model keeps nothing between requests, so every request carries
 * the history it should know about, and every token of it is paid for again.
 */
public final class ContextBudget {

    /** One exchange: what the customer said and what the assistant answered. */
    public record Turn(String customer, String assistant) {

        int tokens() {
            return TokenEstimate.of(customer) + TokenEstimate.of(assistant);
        }
    }

    // region fit
    private final int maxInputTokens;

    /** The most input you choose to send: usually far below the model's context window, for cost and accuracy. */
    public ContextBudget(int maxInputTokens) {
        this.maxInputTokens = maxInputTokens;
    }

    /** The newest whole turns that fit next to the system prompt and the new message, oldest dropped first. */
    public List<Turn> fit(String systemPrompt, List<Turn> history, String newMessage) {
        int left = maxInputTokens - TokenEstimate.of(systemPrompt) - TokenEstimate.of(newMessage);
        if (left < 0) {
            throw new IllegalArgumentException("The system prompt and the new message alone exceed the budget");
        }
        Deque<Turn> kept = new ArrayDeque<>();
        for (int i = history.size() - 1; i >= 0; i--) {
            Turn turn = history.get(i);
            if (turn.tokens() > left) {
                break; // stop here: keeping older turns behind a gap would give the model a broken story
            }
            left -= turn.tokens();
            kept.addFirst(turn);
        }
        return List.copyOf(kept);
    }
    // endregion fit
}
