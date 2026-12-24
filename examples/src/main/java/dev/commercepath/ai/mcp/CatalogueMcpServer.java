package dev.commercepath.ai.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import java.util.List;
import org.springframework.ai.mcp.annotation.provider.tool.SyncStatelessMcpToolProvider;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * A stateless MCP server on Spring MVC, built from the plain modules: the SDK's server, Spring AI's transport and
 * its annotation scanner. The Spring AI starter builds the same pieces from configuration properties.
 */
@Configuration(proxyBeanMethods = false)
public class CatalogueMcpServer {

    public static final String ENDPOINT = "/mcp";

    // region transport
    @Bean
    WebMvcStatelessServerTransport mcpTransport(McpSettings settings) {
        return WebMvcStatelessServerTransport.builder()
                .messageEndpoint(ENDPOINT)
                .contextExtractor(CatalogueMcpServer::caller)
                // The default checks no Origin at all. The MCP spec requires a check against DNS rebinding.
                .securityValidator(DefaultServerTransportSecurityValidator.builder()
                        .allowedOrigins(settings.allowedOrigins())
                        .build())
                .build();
    }

    /**
     * Runs once per request, after Spring Security. It stores the caller worked out from the checked token, never
     * the raw Authorization header, so no tool sees the token itself.
     */
    static McpTransportContext caller(ServerRequest request) {
        return request.principal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(principal -> Caller.context(Caller.of((JwtAuthenticationToken) principal)))
                .orElse(McpTransportContext.EMPTY);
    }
    // endregion transport

    @Bean
    RouterFunction<ServerResponse> mcpRoutes(WebMvcStatelessServerTransport transport) {
        return transport.getRouterFunction();
    }

    // region server
    @Bean(destroyMethod = "close")
    McpStatelessSyncServer mcpServer(WebMvcStatelessServerTransport transport, CatalogueTools tools) {
        return McpServer.sync(transport)
                .serverInfo("shop-catalogue", "1.0.0")
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .tools(new SyncStatelessMcpToolProvider(List.of(tools)).getToolSpecifications())
                // Hides tools the token does not allow from tools/list. Each tool checks the scope again when
                // called, because hiding a tool does not stop a client that already knows its name.
                .addToolFilter((context, tool) -> CatalogueTools.visibleTo(context, tool.name()))
                .build();
    }
    // endregion server
}
