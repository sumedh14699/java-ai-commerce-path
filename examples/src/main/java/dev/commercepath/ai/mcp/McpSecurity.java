package dev.commercepath.ai.mcp;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * The MCP server is an OAuth 2.0 resource server, as the MCP authorization spec asks. The transport itself checks
 * no credentials, so this filter chain is the only thing between the network and the tools.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class McpSecurity {

    // region chain
    @Bean
    SecurityFilterChain mcpChain(HttpSecurity http, JwtDecoder decoder, McpSettings settings) throws Exception {
        http.authorizeHttpRequests(requests -> requests
                        .requestMatchers(CatalogueMcpServer.ENDPOINT).hasAuthority("SCOPE_" + Caller.READ)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.decoder(decoder))
                        .accessDeniedHandler(McpSecurity::insufficientScope)
                        // Serves /.well-known/oauth-protected-resource, where MCP clients learn which
                        // authorization server to ask for a token, and for which scopes.
                        .protectedResourceMetadata(metadata -> metadata.protectedResourceMetadataCustomizer(
                                builder -> builder.resource(settings.resource())   // exactly the URL clients call
                                        .authorizationServer(settings.issuer())
                                        .scope(Caller.READ)
                                        .scope(Caller.CART)
                                        .resourceName("Shop catalogue")
                                        // Spring says true unless told otherwise. This server does not check
                                        // that a token is bound to a client certificate, so it must not claim to.
                                        .tlsClientCertificateBoundAccessTokens(false))))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable());   // no cookie identifies the caller; the token comes in a header
        return http.build();
    }
    // endregion chain

    // region denied
    private static final AccessDeniedHandler PLAIN = new BearerTokenAccessDeniedHandler();

    /**
     * Spring's own 403 says error="insufficient_scope", but not which scope, nor where the metadata is. The MCP
     * spec says a server SHOULD send both, so the client can ask for a token with more scopes.
     */
    static void insufficientScope(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException denied) throws IOException, ServletException {
        if (!request.getRequestURI().equals(request.getContextPath() + CatalogueMcpServer.ENDPOINT)) {
            PLAIN.handle(request, response, denied);   // no scope opens any other path
            return;
        }
        String metadata = ServletUriComponentsBuilder.fromContextPath(request)
                .path("/.well-known/oauth-protected-resource").toUriString();   // built like the 401's
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"insufficient_scope\", scope=\""
                + Caller.READ + "\", resource_metadata=\"" + metadata + "\"");
    }
    // endregion denied

    // region decoder
    /** The audience is this MCP server. A token issued for another API, even by the same issuer, is refused. */
    @Bean
    JwtDecoder mcpJwtDecoder(McpSettings settings) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(settings.jwkSetUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(
                new JwtIssuerValidator(settings.issuer()),
                new JwtAudienceValidator(settings.resource()),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull))));
        return decoder;
    }
    // endregion decoder
}
