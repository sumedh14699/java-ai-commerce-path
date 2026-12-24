package dev.commercepath.ai.springai;

import com.anthropic.models.messages.OutputConfig;
import dev.commercepath.ai.Claude;
import java.time.Duration;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;

/** Builds the real Spring AI chat model. Tests use a scripted model, or point this one at a local fake server. */
public final class ClaudeModels {

    // region model
    /** The real model, with its key from the environment. The key never appears in code or in Git. */
    public static AnthropicChatModel fromEnvironment() {
        return create(System.getenv("ANTHROPIC_API_KEY"), null, Duration.ofSeconds(30));
    }

    public static AnthropicChatModel create(String apiKey, String baseUrl, Duration timeout) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Set ANTHROPIC_API_KEY to call the model");
        }
        AnthropicChatOptions.Builder options = AnthropicChatOptions.builder()
                .model(Claude.MODEL)              // set it: Spring AI's default is an older model
                .maxTokens(16_000)                // thinking counts toward this limit too
                .effort(OutputConfig.Effort.LOW)  // a short extraction needs little thinking
                .timeout(timeout)
                .maxRetries(1)
                .apiKey(apiKey);
        if (baseUrl != null) {
            options.baseUrl(baseUrl);             // only tests change this
        }
        return AnthropicChatModel.builder().options(options.build()).build();
    }
    // endregion model

    private ClaudeModels() {
    }
}
