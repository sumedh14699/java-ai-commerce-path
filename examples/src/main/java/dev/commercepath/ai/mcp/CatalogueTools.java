package dev.commercepath.ai.mcp;

import dev.commercepath.ai.tools.Shop;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.Map;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;

/**
 * The shop's tools for MCP clients: search, stock and the caller's own cart. Placing an order is not here. This
 * server cannot see whether a remote host asked the customer before calling it, so orders stay in the shop's own
 * app, behind the approval step from the tool calling lesson.
 */
public final class CatalogueTools {

    // region scopes
    /** The scope each tool needs. The list filter and every call check the same table. */
    static final Map<String, String> SCOPES = Map.of(
            "search_products", Caller.READ,
            "check_stock", Caller.READ,
            "add_to_cart", Caller.CART);

    static boolean visibleTo(McpTransportContext context, String tool) {
        String scope = SCOPES.get(tool);
        return scope != null && Caller.find(context).map(c -> c.scopes().contains(scope)).orElse(false);
    }
    // endregion scopes

    private final Shop shop;

    public CatalogueTools(Shop shop) {
        this.shop = shop;
    }

    // region read-tools
    @McpTool(name = "search_products", title = "Search products",
            description = "Search the shoe catalogue. Returns matching products with their code, name, price in "
                    + "rupees and the UK sizes in stock. Use it before quoting any price.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public CallToolResult searchProducts(McpTransportContext context,
            @McpToolParam(description = "Words to search for, such as 'running shoes'", required = true)
            String query,
            @McpToolParam(description = "Highest price in rupees, if the customer gave one", required = false)
            Long maxPriceRupees,
            @McpToolParam(description = "UK size, such as '9', if the customer gave one", required = false)
            String size) {
        return ToolResults.run("search_products", () -> {
            Caller.require(context, SCOPES.get("search_products"));
            return shop.search(query, maxPriceRupees, size);
        });
    }

    @McpTool(name = "check_stock", title = "Check stock",
            description = "Check how many pairs of one product are in stock in one UK size.",
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public CallToolResult checkStock(McpTransportContext context,
            @McpToolParam(description = "Product code from search_products, such as 'TR-2'", required = true)
            String sku,
            @McpToolParam(description = "UK size, such as '9'", required = true) String size) {
        return ToolResults.run("check_stock", () -> {
            Caller.require(context, SCOPES.get("check_stock"));
            return shop.stock(sku, size);
        });
    }
    // endregion read-tools

    // region cart-tool
    @McpTool(name = "add_to_cart", title = "Add to cart",
            description = "Add pairs of one product in one UK size to the signed-in customer's cart. Returns the "
                    + "cart and its total, worked out by the shop. It does not place an order.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = false,
                    openWorldHint = false))
    public CallToolResult addToCart(McpTransportContext context,
            @McpToolParam(description = "Product code from search_products", required = true) String sku,
            @McpToolParam(description = "UK size, such as '9'", required = true) String size,
            @McpToolParam(description = "Number of pairs, from 1 to 5", required = true) int quantity) {
        return ToolResults.run("add_to_cart", () -> {
            Caller caller = Caller.require(context, SCOPES.get("add_to_cart"));   // the customer, from the token
            return shop.addToCart(caller.customerId(), sku, size, quantity).describe();
        });
    }
    // endregion cart-tool
}
