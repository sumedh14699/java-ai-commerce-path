package dev.commercepath.ai.mcp;

import dev.commercepath.ai.tools.ShopException;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.lang.System.Logger.Level;
import java.util.function.Supplier;
import tools.jackson.databind.json.JsonMapper;

// region results
/**
 * Builds every tool result, so this class alone decides what an MCP client is told. If a tool method throws,
 * Spring AI 2.1.1 sends the exception's message and its root cause's message as the result text, joined by the
 * operating system's line separator. The root cause can be a database error. So no tool here lets an exception
 * escape.
 */
final class ToolResults {

    private static final System.Logger LOG = System.getLogger(ToolResults.class.getName());
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ToolResults() {}

    static CallToolResult run(String tool, Supplier<?> call) {
        try {
            Object value = call.get();
            String text = value instanceof String s ? s : JSON.writeValueAsString(value);
            return CallToolResult.builder().addTextContent(text).build();
        } catch (ShopException refusal) {
            return error(refusal.getMessage());   // written for customers, so it passes on
        } catch (RuntimeException failure) {
            LOG.log(Level.ERROR, "MCP tool " + tool + " failed", failure);
            return error("The " + tool + " tool failed. Try again later.");
        }
    }

    /** The spec's tool execution error: a normal result with isError set, which the model can read. */
    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }
}
// endregion results
