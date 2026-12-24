package dev.commercepath.ai.mcp;

import dev.commercepath.ai.tools.Shop;
import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

/**
 * Runs the catalogue MCP server. The settings come from properties: shop.mcp.issuer, shop.mcp.resource,
 * shop.mcp.jwk-set-uri and shop.mcp.allowed-origins. On a developer machine, also set server.address=127.0.0.1 so
 * the server is not reachable from the rest of the network.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({CatalogueMcpServer.class, McpSecurity.class})
public class CatalogueMcpApplication {

    @Bean
    Shop shop() {
        return Shop.withSampleCatalogue();
    }

    @Bean
    CatalogueTools catalogueTools(Shop shop) {
        return new CatalogueTools(shop);
    }

    @Bean
    McpSettings mcpSettings(Environment env) {
        return new McpSettings(
                env.getRequiredProperty("shop.mcp.issuer"),
                env.getRequiredProperty("shop.mcp.resource"),
                env.getRequiredProperty("shop.mcp.jwk-set-uri"),
                List.of(env.getProperty("shop.mcp.allowed-origins", String[].class, new String[0])));
    }

    public static void main(String[] args) {
        SpringApplication.run(CatalogueMcpApplication.class, args);
    }
}
