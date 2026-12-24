package dev.commercepath.ai.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.tools.ShopException;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ToolResultsTest {

    static String text(CallToolResult result) {
        assertThat(result.content()).hasSize(1);
        return ((TextContent) result.content().getFirst()).text();
    }

    record Price(String sku, long rupees) {}

    // region results-test
    @Test
    void aValueBecomesJsonText() {
        CallToolResult result = ToolResults.run("t", () -> List.of(new Price("TR-2", 3_499)));
        assertThat(result.isError()).isFalse();
        assertThat(text(result)).isEqualTo("[{\"sku\":\"TR-2\",\"rupees\":3499}]");
    }

    @Test
    void aShopRefusalIsSentOnceAsAnError() {
        CallToolResult result = ToolResults.run("t", () -> {
            throw new ShopException("Only 2 pairs of Trail Runner 2 in UK 9 are in stock");
        });
        assertThat(result.isError()).isTrue();
        assertThat(text(result)).isEqualTo("Only 2 pairs of Trail Runner 2 in UK 9 are in stock");
    }

    @Test
    void anyOtherFailureIsReplacedAndItsCauseStaysInTheLog() {
        CallToolResult result = ToolResults.run("check_stock", () -> {
            throw new IllegalStateException("Stock lookup failed", new SQLException(
                    "FATAL: password authentication failed for user \"shop_rw\" at stock-db.internal:5432"));
        });
        assertThat(result.isError()).isTrue();
        assertThat(text(result)).isEqualTo("The check_stock tool failed. Try again later.");
    }
    // endregion results-test
}
