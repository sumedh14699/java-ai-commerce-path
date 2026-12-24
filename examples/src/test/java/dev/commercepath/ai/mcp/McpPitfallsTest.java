package dev.commercepath.ai.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.tools.Shop;
import dev.commercepath.ai.tools.ShopTools;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncListFilter;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.provider.tool.SyncStatelessMcpToolProvider;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** What goes wrong with the defaults. Each server here is the transport alone, with nothing in front of it. */
class McpPitfallsTest {

    static final JsonMapper JSON = JsonMapper.builder().build();
    final Shop shop = Shop.withSampleCatalogue();

    // region naive-tools
    /** Tools as they are often first written: the customer is an argument, and errors are left to the framework. */
    public static class NaiveTools {

        private final Shop shop;

        NaiveTools(Shop shop) {
            this.shop = shop;
        }

        @McpTool(name = "add_to_cart", description = "Add pairs of a product to a customer's cart.")
        public String addToCart(@McpToolParam(description = "Customer id", required = true) String customerId,
                @McpToolParam(description = "Product code", required = true) String sku,
                @McpToolParam(description = "UK size", required = true) String size,
                @McpToolParam(description = "Number of pairs", required = true) int quantity) {
            return shop.addToCart(customerId, sku, size, quantity).describe();
        }

        @McpTool(name = "check_stock", description = "Check stock of one product in one size.")
        public int checkStock(@McpToolParam(description = "Product code", required = true) String sku,
                @McpToolParam(description = "UK size", required = true) String size) {
            throw new IllegalStateException("Stock lookup failed", new SQLException(
                    "FATAL: password authentication failed for user \"shop_rw\" at stock-db.internal:5432"));
        }
    }
    // endregion naive-tools

    /** A stateless server on the transport's defaults, called through MockMvc with no web server. */
    static MockMvcTester serve(List<SyncToolSpecification> tools, McpSyncListFilter<Tool> filter) {
        WebMvcStatelessServerTransport transport = WebMvcStatelessServerTransport.builder()
                .messageEndpoint("/mcp")
                .build();
        McpServer.StatelessSyncSpecification server = McpServer.sync(transport)
                .serverInfo("naive-shop", "1.0.0")
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .tools(tools);
        if (filter != null) {
            server.addToolFilter(filter);
        }
        server.build();
        return MockMvcTester.create(MockMvcBuilders.routerFunctions(transport.getRouterFunction()).build());
    }

    List<SyncToolSpecification> naive() {
        return new SyncStatelessMcpToolProvider(List.of(new NaiveTools(shop))).getToolSpecifications();
    }

    static MvcTestResult send(MockMvcTester mvc, String origin, String method, Map<String, Object> params) {
        var request = mvc.post().uri("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(JSON.writeValueAsString(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params)));
        if (origin != null) {
            request.header("Origin", origin);
        }
        return request.exchange();
    }

    static JsonNode result(MvcTestResult response) throws Exception {
        assertThat(response).hasStatusOk();
        return JSON.readTree(response.getResponse().getContentAsString()).path("result");
    }

    static List<String> toolNames(JsonNode listResult) {
        return listResult.path("tools").valueStream().map(tool -> tool.path("name").asString()).toList();
    }

    static Map<String, Object> call(String tool, Map<String, Object> arguments) {
        return Map.of("name", tool, "arguments", arguments);
    }

    // region open-endpoint
    @Test
    void anyoneWhoCanReachTheEndpointCanUseEveryTool() throws Exception {
        MockMvcTester mvc = serve(naive(), null);

        // No Authorization header, and the customer id is whatever the caller sends.
        JsonNode added = result(send(mvc, null, "tools/call", call("add_to_cart",
                Map.of("customerId", "c-someone-else", "sku", "TR-2", "size", "9", "quantity", 2))));

        assertThat(added.path("isError").asBoolean()).isFalse();
        assertThat(shop.cart("c-someone-else").lines()).hasSize(1);
    }

    @Test
    void theTransportAcceptsAPageFromAnySite() throws Exception {
        MockMvcTester mvc = serve(naive(), null);
        JsonNode listed = result(send(mvc, "https://evil.example", "tools/list", Map.of()));
        assertThat(toolNames(listed)).contains("add_to_cart");
    }
    // endregion open-endpoint

    // region hidden-tool
    @Test
    void hidingAToolFromTheListDoesNotStopACallToIt() throws Exception {
        MockMvcTester mvc = serve(naive(), (context, tool) -> !tool.name().equals("add_to_cart"));

        assertThat(toolNames(result(send(mvc, null, "tools/list", Map.of())))).doesNotContain("add_to_cart");
        JsonNode added = result(send(mvc, null, "tools/call", call("add_to_cart",
                Map.of("customerId", "c-1", "sku", "TR-2", "size", "9", "quantity", 1))));
        assertThat(added.path("isError").asBoolean()).isFalse();   // a client that knows the name still gets in
        assertThat(shop.cart("c-1").lines()).hasSize(1);
    }
    // endregion hidden-tool

    // region error-leak
    @Test
    void anExceptionsMessageAndItsRootCauseGoToTheClient() throws Exception {
        MockMvcTester mvc = serve(naive(), null);

        JsonNode failed = result(send(mvc, null, "tools/call", call("check_stock", Map.of("sku", "TR-2", "size", "9"))));

        assertThat(failed.path("isError").asBoolean()).isTrue();
        assertThat(failed.path("content").get(0).path("text").asString()).isEqualTo("Stock lookup failed"
                + System.lineSeparator()   // "\r\n" on Windows, "\n" on Linux
                + "FATAL: password authentication failed for user \"shop_rw\" at stock-db.internal:5432");
    }
    // endregion error-leak

    // region confirmation
    @Test
    void anMcpServerDoesNotPauseForToolsThatNeedConfirmation() throws Exception {
        // The tool calling lesson's tools, bridged as they are. placeOrder is marked requiresConfirmation = true.
        List<SyncToolSpecification> bridged = Arrays.stream(ToolCallbacks.from(new ShopTools(shop)))
                .map(callback -> McpToolUtils.toStatelessSyncToolSpecification(callback, null))
                .toList();
        MockMvcTester mvc = serve(bridged, null);

        JsonNode listed = result(send(mvc, null, "tools/list", Map.of()));
        JsonNode placeOrder = listed.path("tools").valueStream()
                .filter(tool -> tool.path("name").asString().equals("placeOrder")).findFirst().orElseThrow();
        System.out.println("MCP BRIDGED " + placeOrder);
        assertThat(placeOrder.has("annotations")).isFalse();   // nothing tells the client it needs approval

        JsonNode called = result(send(mvc, null, "tools/call", call("placeOrder", Map.of())));
        System.out.println("MCP BRIDGED CALL " + called);
        // The call reached the method. Only the method's own check, that an approved total came with it, stopped it.
        assertThat(called.path("content").get(0).path("text").asString()).contains("without an approved total");
        assertThat(shop.orders()).isEmpty();
    }
    // endregion confirmation
}
