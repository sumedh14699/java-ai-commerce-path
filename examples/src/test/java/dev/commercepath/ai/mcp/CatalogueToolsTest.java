package dev.commercepath.ai.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.tools.Shop;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The tools called directly, without a server, with the context the server would build. */
class CatalogueToolsTest {

    final Shop shop = Shop.withSampleCatalogue();
    final CatalogueTools tools = new CatalogueTools(shop);

    static McpTransportContext as(String customerId, String... scopes) {
        return Caller.context(new Caller(customerId, Set.of(scopes)));
    }

    static String text(CallToolResult result) {
        return ((TextContent) result.content().getFirst()).text();
    }

    @Test
    void theToolListFollowsTheSameScopeTableAsTheCalls() {
        McpTransportContext reader = as("c-42", Caller.READ);
        assertThat(List.of("search_products", "check_stock", "add_to_cart", "place_order"))
                .filteredOn(tool -> CatalogueTools.visibleTo(reader, tool))
                .containsExactly("search_products", "check_stock");
        assertThat(CatalogueTools.visibleTo(McpTransportContext.EMPTY, "search_products")).isFalse();
        assertThat(CatalogueTools.SCOPES).doesNotContainKey("place_order");   // not offered over MCP at all
    }

    @Test
    void theCartBelongsToTheTokensCustomer() {
        CallToolResult result = tools.addToCart(as("c-42", Caller.READ, Caller.CART), "TR-2", "9", 2);
        assertThat(text(result)).isEqualTo("2 x Trail Runner 2, UK 9, ₹6,998. Total ₹6,998");
        assertThat(shop.cart("c-42").totalRupees()).isEqualTo(6_998);
    }

    @Test
    void theShopsLimitsStillApply() {
        CallToolResult result = tools.addToCart(as("c-42", Caller.READ, Caller.CART), "TR-2", "9", 3);
        assertThat(result.isError()).isTrue();
        assertThat(text(result)).isEqualTo("Only 2 pairs of Trail Runner 2 in UK 9 are in stock");
    }

    @Test
    void withoutAVerifiedCallerNothingRuns() {
        CallToolResult result = tools.searchProducts(McpTransportContext.EMPTY, "running", null, null);
        assertThat(result.isError()).isTrue();
        assertThat(text(result)).isEqualTo("This request has no verified caller.");
    }
}
