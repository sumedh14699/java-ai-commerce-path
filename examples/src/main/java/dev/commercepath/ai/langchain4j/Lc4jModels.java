package dev.commercepath.ai.langchain4j;

import dev.commercepath.ai.Claude;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import java.time.Duration;
import java.util.Map;

/** Builds the real LangChain4j chat model. Tests use a scripted model, or point this one at a local fake server. */
public final class Lc4jModels {

    // region model
    public static AnthropicChatModel fromEnvironment() {
        return create(System.getenv("ANTHROPIC_API_KEY"), "https://api.anthropic.com/v1/", Duration.ofSeconds(30));
    }

    static AnthropicChatModel create(String apiKey, String baseUrl, Duration timeout) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Set ANTHROPIC_API_KEY to call the model");
        }
        return AnthropicChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(Claude.MODEL)
                .maxTokens(16_000)
                // No effort setting in this version's builder, so it goes in as a raw request field.
                .customParameters(Map.of("output_config", Map.of("effort", "low")))
                .timeout(timeout)
                .maxRetries(1)
                .build();
    }
    // endregion model

    private Lc4jModels() {
    }
}
