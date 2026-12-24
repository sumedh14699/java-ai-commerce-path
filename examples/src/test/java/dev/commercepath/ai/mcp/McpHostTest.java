package dev.commercepath.ai.mcp;

import static dev.commercepath.ai.FakeAnthropicServer.textBlock;
import static dev.commercepath.ai.FakeAnthropicServer.thinkingBlock;
import static dev.commercepath.ai.FakeAnthropicServer.toolUseBlock;
import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.ai.FakeAnthropicServer;
import dev.commercepath.ai.springai.ClaudeModels;
import dev.commercepath.spring.security.TestTokens;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The other side: an application that gives Claude the server's tools through Spring AI's MCP client. Claude is
 * the local fake of the Messages API; the MCP server is the real one on a random port.
 */
@SpringBootTest(classes = CatalogueMcpApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "shop.mcp.issuer=" + TestTokens.ISSUER,
            "shop.mcp.resource=" + McpTokens.RESOURCE,
            "shop.mcp.allowed-origins=https://shop.example.com"
        })
class McpHostTest {

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("shop.mcp.jwk-set-uri", TestTokens::jwksUri);
    }

    @LocalServerPort
    int port;

    final FakeAnthropicServer api = FakeAnthropicServer.start();
    final List<String> sentToMcp = new CopyOnWriteArrayList<>();

    @AfterEach
    void stop() {
        api.close();
    }

    /** An MCP client that also records every request body it sends to the server. */
    McpSyncClient recordingClient(String token) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://localhost:" + port)
                .endpoint(CatalogueMcpServer.ENDPOINT)
                .requestBuilder(HttpRequest.newBuilder().header("Authorization", "Bearer " + token))
                .addHttpRequestCustomizer((request, method, uri, body, context) -> sentToMcp.add(body))
                .build();
        McpSyncClient client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(10)).build();
        client.initialize();
        return client;
    }

    // region host-test
    @Test
    void claudeGetsTheServersToolsAndItsAnswers() {
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"), toolUseBlock("toolu_1", "search_products",
                        Map.of("query", "running shoes", "maxPriceRupees", 4000, "size", "9"))))
                .thenReplying("end_turn", List.of(thinkingBlock("sig-2"), textBlock("The Trail Runner 2 is ₹3,499.")));

        try (McpSyncClient mcp = recordingClient(McpTokens.reader("c-host-1"))) {
            ChatClient chat = ChatClient.create(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5)));
            String answer = chat.prompt()
                    .user("Running shoes under ₹4,000, size 9")
                    .tools(SyncMcpToolCallbackProvider.builder().mcpClients(mcp).build())
                    .call()
                    .content();

            assertThat(answer).isEqualTo("The Trail Runner 2 is ₹3,499.");
        }
        JsonNode first = api.requests().get(0).body();
        List<String> names = first.path("tools").valueStream().map(t -> t.path("name").asString()).toList();
        assertThat(names).containsExactlyInAnyOrder("search_products", "check_stock");   // what the token allows
        JsonNode search = first.path("tools").valueStream()
                .filter(t -> t.path("name").asString().equals("search_products")).findFirst().orElseThrow();
        assertThat(search.path("description").asString())   // the server's words go into Claude's request as they are
                .startsWith("Search the shoe catalogue.");

        JsonNode result = api.requests().get(1).body().path("messages").get(2).path("content").get(0);
        assertThat(result.path("type").asString()).isEqualTo("tool_result");
        // Spring AI hands Claude the MCP result's content blocks as JSON text, so the shop's JSON is inside it.
        JsonNode blocks = JsonMapper.builder().build().readTree(result.path("content").asString());
        assertThat(blocks.get(0).path("text").asString()).contains("\"priceRupees\":3499");
    }
    // endregion host-test

    // region meta-test
    @Test
    void theToolContextIsSentToTheMcpServer() {
        api.thenReplying("tool_use", List.of(thinkingBlock("sig-1"),
                        toolUseBlock("toolu_1", "check_stock", Map.of("sku", "TR-2", "size", "9"))))
                .thenReplying("end_turn", List.of(thinkingBlock("sig-2"), textBlock("Two pairs are left.")));

        try (McpSyncClient mcp = recordingClient(McpTokens.reader("c-host-2"))) {
            ChatClient.create(ClaudeModels.create("test-key", api.baseUrl(), Duration.ofSeconds(5))).prompt()
                    .user("Is the Trail Runner 2 in stock in UK 9?")
                    .tools(SyncMcpToolCallbackProvider.builder().mcpClients(mcp).build())
                    // In the tool calling lesson this stayed in the application. Here it does not.
                    .toolContext(Map.of("customerId", "c-host-2", "sessionSecret", "s3cr3t"))
                    .call()
                    .content();
        }
        String toolCall = sentToMcp.stream().filter(body -> body != null && body.contains("\"tools/call\""))
                .findFirst().orElseThrow();
        System.out.println("MCP TOOLS/CALL " + toolCall);
        assertThat(toolCall).contains("\"_meta\"").contains("\"sessionSecret\":\"s3cr3t\"");
        assertThat(api.requests()).allSatisfy(request -> assertThat(request.rawBody()).doesNotContain("s3cr3t"));
    }
    // endregion meta-test
}
