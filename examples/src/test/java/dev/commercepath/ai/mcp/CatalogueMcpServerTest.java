package dev.commercepath.ai.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.spring.security.TestTokens;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The server on a real port, called by the MCP Java SDK's client over HTTP. */
@SpringBootTest(classes = CatalogueMcpApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "shop.mcp.issuer=" + TestTokens.ISSUER,
            "shop.mcp.resource=" + McpTokens.RESOURCE,
            "shop.mcp.allowed-origins=https://shop.example.com"
        })
class CatalogueMcpServerTest {

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("shop.mcp.jwk-set-uri", TestTokens::jwksUri);
    }

    @LocalServerPort
    int port;

    @Autowired
    Shop shop;

    static String text(CallToolResult result) {
        return ((TextContent) result.content().getFirst()).text();
    }

    // region list-test
    @Test
    void aClientSeesOnlyTheToolsItsTokenAllows() {
        try (McpSyncClient reader = McpTokens.connect(port, McpTokens.reader("c-list-1"));
                McpSyncClient shopper = McpTokens.connect(port, McpTokens.shopper("c-list-2"))) {
            assertThat(reader.listTools().tools()).extracting(Tool::name)
                    .containsExactlyInAnyOrder("search_products", "check_stock");
            assertThat(shopper.listTools().tools()).extracting(Tool::name)
                    .containsExactlyInAnyOrder("search_products", "check_stock", "add_to_cart");
        }
    }

    @Test
    void theSchemaAsksOnlyForWhatTheModelShouldChoose() {
        try (McpSyncClient client = McpTokens.connect(port, McpTokens.shopper("c-list-3"))) {
            Map<String, Tool> tools = client.listTools().tools().stream()
                    .collect(java.util.stream.Collectors.toMap(Tool::name, t -> t));
            assertThat(properties(tools.get("search_products"))).containsOnlyKeys("query", "maxPriceRupees", "size");
            assertThat(tools.get("search_products").inputSchema().get("required")).isEqualTo(java.util.List.of("query"));
            assertThat(properties(tools.get("add_to_cart"))).containsOnlyKeys("sku", "size", "quantity");   // no customer
            assertThat(tools.get("search_products").annotations().readOnlyHint()).isTrue();
            assertThat(tools.get("add_to_cart").annotations().readOnlyHint()).isFalse();
        }
    }
    // endregion list-test

    @SuppressWarnings("unchecked")
    static Map<String, Object> properties(Tool tool) {
        return (Map<String, Object>) tool.inputSchema().get("properties");
    }

    // region call-test
    @Test
    void searchReturnsTheShopsOwnPrices() {
        try (McpSyncClient client = McpTokens.connect(port, McpTokens.reader("c-call-1"))) {
            CallToolResult result = client.callTool(McpTokens.call("search_products",
                    Map.of("query", "running shoes", "maxPriceRupees", 4000, "size", "9")));
            assertThat(result.isError()).isFalse();
            assertThat(text(result)).contains("\"sku\":\"TR-2\"").contains("\"priceRupees\":3499");
        }
    }

    @Test
    void eachCustomerFillsTheirOwnCart() {
        try (McpSyncClient asha = McpTokens.connect(port, McpTokens.shopper("c-asha"));
                McpSyncClient ravi = McpTokens.connect(port, McpTokens.shopper("c-ravi"))) {
            CallToolResult first = asha.callTool(McpTokens.call("add_to_cart",
                    Map.of("sku", "TR-2", "size", "9", "quantity", 1)));
            CallToolResult second = ravi.callTool(McpTokens.call("add_to_cart",
                    Map.of("sku", "CW-1", "size", "9", "quantity", 1)));
            assertThat(first.isError()).isFalse();
            assertThat(text(first)).isEqualTo("1 x Trail Runner 2, UK 9, ₹3,499. Total ₹3,499");
            assertThat(second.isError()).isFalse();
            assertThat(shop.cart("c-asha").lines()).extracting(Shop.CartLine::sku).containsExactly("TR-2");
            assertThat(shop.cart("c-ravi").lines()).extracting(Shop.CartLine::sku).containsExactly("CW-1");
        }
    }
    // endregion call-test

    // region refusal-test
    @Test
    void aToolTheTokenDoesNotAllowIsRefusedEvenWhenCalledByName() {
        try (McpSyncClient reader = McpTokens.connect(port, McpTokens.reader("c-refuse-1"))) {
            CallToolResult result = reader.callTool(McpTokens.call("add_to_cart",
                    Map.of("sku", "TR-2", "size", "9", "quantity", 1)));
            assertThat(result.isError()).isTrue();
            assertThat(text(result)).contains("needs the cart:write scope");
            assertThat(shop.cart("c-refuse-1").lines()).isEmpty();
        }
    }

    @Test
    void aShopRefusalReachesTheClientAsAnErrorResult() {
        try (McpSyncClient client = McpTokens.connect(port, McpTokens.reader("c-refuse-2"))) {
            CallToolResult result = client.callTool(McpTokens.call("check_stock",
                    Map.of("sku", "XX-9", "size", "9")));
            assertThat(result.isError()).isTrue();
            assertThat(text(result)).isEqualTo("No product has the code XX-9");   // written for customers
        }
    }
    // endregion refusal-test
}
