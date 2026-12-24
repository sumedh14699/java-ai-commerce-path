package dev.commercepath.ai.tools;

import java.lang.System.Logger.Level;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;

// region safe-errors
/**
 * Decides what the model is told when a tool fails. A shop refusal is written for customers, so it passes on. Any
 * other failure is logged in full and the model gets a short, fixed message: exception text can hold host names,
 * SQL or customer data, and everything in a tool result is sent to the model provider.
 */
public final class SafeToolErrors implements ToolExecutionExceptionProcessor {

    private static final System.Logger LOG = System.getLogger(SafeToolErrors.class.getName());

    @Override
    public String process(ToolExecutionException exception) {
        String tool = exception.getToolDefinition().name();
        Throwable cause = exception.getCause();
        if (cause instanceof Error error) {
            throw error;
        }
        if (cause instanceof ShopException refusal) {
            return "Error: " + refusal.getMessage();
        }
        LOG.log(Level.ERROR, "Tool " + tool + " failed", exception);
        // Spring AI 2.1.1 sends this as an ordinary tool result, without is_error, so the text says it is an error.
        return "Error: the " + tool + " tool failed. Do not call it again. Tell the customer that something went "
                + "wrong and that they can try again later.";
    }
}
// endregion safe-errors
