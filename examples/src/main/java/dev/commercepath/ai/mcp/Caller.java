package dev.commercepath.ai.mcp;

import dev.commercepath.ai.tools.ShopException;
import io.modelcontextprotocol.common.McpTransportContext;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

// region caller
/**
 * Who is calling, as the validated access token says. The server works this out once per request and puts it in
 * the MCP transport context. No tool takes a customer id as an argument.
 *
 * @param customerId the token's subject
 * @param scopes what the token allows, such as {@code catalogue:read}
 */
public record Caller(String customerId, Set<String> scopes) {

    public static final String READ = "catalogue:read";
    public static final String CART = "cart:write";

    static final String KEY = "shop.caller";

    public Caller {
        scopes = Set.copyOf(scopes);
    }

    /** The caller from a token Spring Security has already checked: signature, issuer, audience and expiry. */
    static Caller of(JwtAuthenticationToken token) {
        Set<String> scopes = token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority != null && authority.startsWith("SCOPE_"))
                .map(authority -> authority.substring("SCOPE_".length()))
                .collect(Collectors.toSet());
        return new Caller(token.getToken().getSubject(), scopes);
    }

    static McpTransportContext context(Caller caller) {
        return McpTransportContext.create(Map.of(KEY, caller));
    }

    static Optional<Caller> find(McpTransportContext context) {
        return context.get(KEY) instanceof Caller caller ? Optional.of(caller) : Optional.empty();
    }

    /** The caller, if the token allows this scope. Otherwise the tool call fails with a message for the client. */
    static Caller require(McpTransportContext context, String scope) {
        Caller caller = find(context).orElseThrow(() -> new ShopException("This request has no verified caller."));
        if (!caller.scopes().contains(scope)) {
            throw new ShopException("This token does not allow that. It needs the " + scope + " scope.");
        }
        return caller;
    }
}
// endregion caller
