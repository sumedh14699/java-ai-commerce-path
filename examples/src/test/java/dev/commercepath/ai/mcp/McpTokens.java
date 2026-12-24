package dev.commercepath.ai.mcp;

import dev.commercepath.spring.security.TestTokens;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;

// region tokens
/**
 * Tokens for the MCP server, signed by the test authorization server from the Spring Security lesson. Its default
 * customer token is for the shop's REST API, so here the audience is changed to the MCP server's URL.
 */
final class McpTokens {

    static final String RESOURCE = "https://shop.example.com/mcp";

    private McpTokens() {}

    /** May search and check stock. */
    static String reader(String customerId) {
        return TestTokens.customer(claims -> claims.audience(List.of(RESOURCE)).subject(customerId)
                .claim("scope", Caller.READ));
    }

    /** May also fill their own cart. */
    static String shopper(String customerId) {
        return TestTokens.customer(claims -> claims.audience(List.of(RESOURCE)).subject(customerId)
                .claim("scope", Caller.READ + " " + Caller.CART));
    }

    /** A real MCP client over HTTP, as an MCP host would connect, with the token in every request. */
    static McpSyncClient connect(int port, String token) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://localhost:" + port)
                .endpoint(CatalogueMcpServer.ENDPOINT)
                .requestBuilder(HttpRequest.newBuilder().header("Authorization", "Bearer " + token))
                .build();
        McpSyncClient client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(10)).build();
        client.initialize();
        return client;
    }

    static CallToolRequest call(String tool, Map<String, Object> arguments) {
        return CallToolRequest.builder(tool).arguments(arguments).build();
    }
}
// endregion tokens
