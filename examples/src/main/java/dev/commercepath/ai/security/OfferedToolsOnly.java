package dev.commercepath.ai.security;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * Picks the tools a chat offers, and refuses a reply that asks for any other tool before any of its calls run.
 * Spring AI refuses such a call too, but only when it reaches it, after the calls before it in the reply have run.
 */
public final class OfferedToolsOnly implements ToolCallingManager {

    /** The model asked for a tool the request did not offer. Nothing from that reply ran. */
    public static final class NotOffered extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final String toolName;

        NotOffered(String toolName) {
            super("The model asked for " + toolName + ", which this request does not offer");
            this.toolName = toolName;
        }

        public String toolName() {
            return toolName;
        }
    }

    private final ToolCallingManager delegate;

    public OfferedToolsOnly(ToolCallingManager delegate) {
        this.delegate = delegate;
    }

    // region pick
    /** The tools with these names. A name with no tool is a typo or a renamed method, so it fails at once. */
    public static ToolCallback[] pick(List<String> names, Object... toolObjects) {
        Map<String, ToolCallback> byName = Arrays.stream(ToolCallbacks.from(toolObjects))
                .collect(Collectors.toMap(tool -> tool.getToolDefinition().name(), Function.identity()));
        return names.stream()
                .map(name -> {
                    ToolCallback tool = byName.get(name);
                    if (tool == null) {
                        throw new IllegalArgumentException("No tool is named " + name + "; there are "
                                + byName.keySet().stream().sorted().toList());
                    }
                    return tool;
                })
                .toArray(ToolCallback[]::new);
    }
    // endregion pick

    // region check
    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse response) {
        checkEveryCall(prompt, response);
        return delegate.executeToolCalls(prompt, response);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse response, ToolCallDecisions decisions) {
        checkEveryCall(prompt, response);
        return delegate.executeToolCalls(prompt, response, decisions);
    }

    private static void checkEveryCall(Prompt prompt, ChatResponse response) {
        Set<String> offered = prompt.getOptions() instanceof ToolCallingChatOptions options
                ? options.getToolCallbacks().stream().map(t -> t.getToolDefinition().name()).collect(Collectors.toSet())
                : Set.of();
        for (Generation generation : response.getResults()) {
            for (AssistantMessage.ToolCall call : generation.getOutput().getToolCalls()) {
                if (!offered.contains(call.name())) {
                    throw new NotOffered(call.name());
                }
            }
        }
    }
    // endregion check

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions options) {
        return delegate.resolveToolDefinitions(options);
    }
}
