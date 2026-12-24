package dev.commercepath.ai.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.spring.security.TestTokens;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The HTTP edge of the server, with a plain HTTP client so every status and header is visible. */
@SpringBootTest(classes = CatalogueMcpApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "shop.mcp.issuer=" + TestTokens.ISSUER,
            "shop.mcp.resource=" + McpTokens.RESOURCE,
            "shop.mcp.allowed-origins=https://shop.example.com"
        })
class McpSecurityTest {

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("shop.mcp.jwk-set-uri", TestTokens::jwksUri);
    }

    @LocalServerPort
    int port;

    static final String LIST_TOOLS = """
            {"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}""";

    HttpResponse<String> post(String token, String origin) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", "2025-11-25")
                .POST(HttpRequest.BodyPublishers.ofString(LIST_TOOLS));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (origin != null) {
            request.header("Origin", origin);
        }
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    // region token-tests
    @Test
    void withoutATokenTheServerSaysWhereToGetOne() throws Exception {
        HttpResponse<String> response = post(null, null);
        System.out.println("MCP 401 " + response.headers().map());
        assertThat(response.statusCode()).isEqualTo(401);
        // The URL is built from the request's own host: behind a proxy, the app must see the public host.
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer resource_metadata=\"http://"
                + "localhost:" + port + "/.well-known/oauth-protected-resource\"");
    }

    @Test
    void aTokenIssuedForAnotherApiIsRefused() throws Exception {
        String forTheRestApi = TestTokens.customer(claims -> claims.claim("scope", Caller.READ));   // aud: the shop API
        assertThat(post(forTheRestApi, null).statusCode()).isEqualTo(401);
    }

    @Test
    void aTokenWithoutTheReadScopeIsForbidden() throws Exception {
        String noScope = TestTokens.customer(claims -> claims.audience(List.of(McpTokens.RESOURCE))
                .claim("scope", "orders:read"));
        assertThat(post(noScope, null).statusCode()).isEqualTo(403);
    }

    @Test
    void theMetadataNamesTheResourceTheIssuerAndTheScopes() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                    URI.create("http://localhost:" + port + "/.well-known/oauth-protected-resource")).build(),
                    HttpResponse.BodyHandlers.ofString());
            System.out.println("MCP METADATA " + response.body());
            JsonNode metadata = JsonMapper.builder().build().readTree(response.body());
            assertThat(metadata.path("resource").asString()).isEqualTo(McpTokens.RESOURCE);
            assertThat(metadata.path("authorization_servers").get(0).asString()).isEqualTo(TestTokens.ISSUER);
            assertThat(metadata.path("scopes_supported").valueStream().map(JsonNode::asString))
                    .containsExactly(Caller.READ, Caller.CART);
            assertThat(metadata.path("tls_client_certificate_bound_access_tokens").asBoolean()).isFalse();
        }
    }
    // endregion token-tests

    // region origin-tests
    @Test
    void aPageFromAnotherSiteIsRefused() throws Exception {
        HttpResponse<String> response = post(McpTokens.reader("c-origin-1"), "https://evil.example");
        System.out.println("MCP ORIGIN " + response.statusCode() + " " + response.body());
        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void theShopsOwnPageAndClientsWithoutAnOriginAreServed() throws Exception {
        assertThat(post(McpTokens.reader("c-origin-2"), "https://shop.example.com").statusCode()).isEqualTo(200);
        HttpResponse<String> response = post(McpTokens.reader("c-origin-3"), null);
        System.out.println("MCP LIST " + response.statusCode() + " " + response.headers().map() + " " + response.body());
        assertThat(response.statusCode()).isEqualTo(200);
    }
    // endregion origin-tests
}
