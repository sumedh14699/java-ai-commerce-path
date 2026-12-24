package dev.commercepath.ai.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.ai.tools.ShopException;
import io.modelcontextprotocol.common.McpTransportContext;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class CallerTest {

    static JwtAuthenticationToken token(String subject, String... authorities) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt, java.util.Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new).toList());
    }

    @Test
    void theCallerIsTheTokensSubjectWithItsScopes() {
        Caller caller = Caller.of(token("c-42", "SCOPE_catalogue:read", "SCOPE_cart:write", "ROLE_USER"));
        assertThat(caller).isEqualTo(new Caller("c-42", Set.of("catalogue:read", "cart:write")));
    }

    @Test
    void aCallNeedsAVerifiedCallerWithTheRightScope() {
        McpTransportContext reader = Caller.context(new Caller("c-42", Set.of(Caller.READ)));
        assertThat(Caller.require(reader, Caller.READ).customerId()).isEqualTo("c-42");
        assertThatThrownBy(() -> Caller.require(reader, Caller.CART)).isInstanceOf(ShopException.class)
                .hasMessage("This token does not allow that. It needs the cart:write scope.");
        assertThatThrownBy(() -> Caller.require(McpTransportContext.EMPTY, Caller.READ))
                .hasMessage("This request has no verified caller.");
    }
}
