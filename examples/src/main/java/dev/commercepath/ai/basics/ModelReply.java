package dev.commercepath.ai.basics;

/**
 * A model's answer with the reason it stopped. An HTTP 200 does not mean the answer is complete.
 */
public record ModelReply(String text, StopReason stopReason, CallUsage usage) {

    // region stop
    /** The Messages API's stop reasons that a plain text call can return. */
    public enum StopReason {
        END_TURN, STOP_SEQUENCE, MAX_TOKENS, MODEL_CONTEXT_WINDOW_EXCEEDED, REFUSAL;

        public static StopReason fromApi(String value) {
            return valueOf(value.toUpperCase(java.util.Locale.ROOT));
        }
    }

    /** The answer was cut off: by max_tokens, or by the context window. */
    public static final class Truncated extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Truncated(StopReason reason) {
            super("The answer stopped early (" + reason + "); it is incomplete");
        }
    }

    /** The model declined to answer. The API returns this as a normal response, not an error. */
    public static final class Refused extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Refused() {
            super("The model declined to answer");
        }
    }

    /** The text, only if the model finished its answer. */
    public String completeText() {
        return switch (stopReason) {
            case END_TURN, STOP_SEQUENCE -> text;
            case MAX_TOKENS, MODEL_CONTEXT_WINDOW_EXCEEDED -> throw new Truncated(stopReason);
            case REFUSAL -> throw new Refused();
        };
    }
    // endregion stop
}
