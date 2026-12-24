package dev.commercepath.ai.mcp;

import java.util.List;
import java.util.Objects;

/**
 * Where tokens come from, who they must be for, and which web pages may call the server.
 *
 * @param issuer the authorization server; every token's iss claim must equal it
 * @param resource this MCP server's public URL; every token's aud claim must contain it
 * @param jwkSetUri where the authorization server publishes the keys that check signatures
 * @param allowedOrigins browser origins that may call the server; requests without an Origin header are not
 *     from a browser page and are not affected
 */
public record McpSettings(String issuer, String resource, String jwkSetUri, List<String> allowedOrigins) {

    public McpSettings {
        Objects.requireNonNull(issuer, "issuer");
        Objects.requireNonNull(resource, "resource");
        Objects.requireNonNull(jwkSetUri, "jwkSetUri");
        allowedOrigins = List.copyOf(allowedOrigins);
    }
}
