package dev.commercepath.ai.basics;

/**
 * A rough token count, for budgeting before a call. Bills and limits use the counts that the API reports in
 * each response, or its token counting endpoint, never this estimate.
 */
public final class TokenEstimate {

    // region estimate
    // Anthropic's models overview: on the current tokenizer, 1M tokens is roughly 2.5M Unicode characters.
    // The ratio depends on the model, the language and the content, so this is only an estimate.
    static final double CHARS_PER_TOKEN = 2.5;

    public static int of(String text) {
        return (int) Math.ceil(text.length() / CHARS_PER_TOKEN);
    }
    // endregion estimate

    private TokenEstimate() {
    }
}
