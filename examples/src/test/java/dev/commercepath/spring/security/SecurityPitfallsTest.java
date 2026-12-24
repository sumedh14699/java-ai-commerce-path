package dev.commercepath.spring.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class SecurityPitfallsTest {

    static TestShop shop;

    @BeforeAll
    static void start() {
        shop = TestShop.start(SecurityConfig.class, ShopController.class, AccessDeniedAdvice.class, Reports.class);
    }

    @AfterAll
    static void stop() {
        shop.close();
    }

    // region skew
    /** Clocks drift, so the expiry check allows 60 seconds by default. Keep access tokens short-lived. */
    @Test
    void aTokenThatExpired30SecondsAgoIsStillAccepted() {
        Instant now = Instant.now();
        String token = TestTokens.customer(claims -> claims
                .issuedAt(now.minus(Duration.ofMinutes(5)))
                .expiresAt(now.minus(Duration.ofSeconds(30))));

        assertThat(shop.get("/orders/ord-1", token)).hasStatusOk();
    }
    // endregion skew

    // region no-exp
    /**
     * The default validators check exp only when it is there, so a token with no expiry works for ever.
     * SecurityConfig adds a validator that requires it; this decoder has only the defaults and the issuer.
     */
    @Test
    void theDefaultValidatorsAcceptATokenWithNoExpiry() {
        NimbusJwtDecoder defaults = NimbusJwtDecoder.withJwkSetUri(TestTokens.jwksUri()).build();
        defaults.setJwtValidator(JwtValidators.createDefaultWithIssuer(TestTokens.ISSUER));
        String token = TestTokens.customer(claims -> claims.claims(all -> all.remove("exp")));

        Jwt decoded = defaults.decode(token);

        assertThat(decoded.getSubject()).isEqualTo("c-42");
        assertThat(decoded.getExpiresAt()).isNull();
    }
    // endregion no-exp

    // region typ
    /** RFC 9068 tokens say typ at+jwt. The default validators accept only JWT, or no typ at all. */
    @Test
    void theDefaultValidatorsRefuseAnAtJwtToken() {
        assertThat(shop.get("/orders/ord-1", TestTokens.typed("JWT"))).hasStatusOk();
        assertThat(shop.get("/orders/ord-1", TestTokens.typed("at+jwt"))).hasStatus(HttpStatus.UNAUTHORIZED);
    }
    // endregion typ

    // region prefix
    /** Scopes become authorities with the prefix SCOPE_, so this rule matches nobody. */
    @Test
    void anAuthorityWithoutThePrefixNeverMatches() {
        assertThat(shop.get("/reports/daily", TestTokens.customer(claims -> claims.claim("scope", "reports:read"))))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @RestController
    static class Reports {

        @GetMapping("/reports/daily")
        @PreAuthorize("hasAuthority('reports:read')")   // should be 'SCOPE_reports:read'
        String daily() {
            return "report";
        }
    }
    // endregion prefix

    // region permit-all
    /** permitAll lets anonymous requests in, but a token that is sent is still checked, and a bad one fails. */
    @Test
    void aBadTokenIsRefusedEvenOnAPublicEndpoint() {
        assertThat(shop.mvc.get().uri("/products/RUN-9")).hasStatusOk();
        assertThat(shop.get("/products/RUN-9", TestTokens.signedByStranger())).hasStatus(HttpStatus.UNAUTHORIZED);
    }
    // endregion permit-all

    // region mock-jwt
    /**
     * The jwt() helper puts an authenticated token straight into the security context. The decoder never runs,
     * so a test written this way proves nothing about signatures, issuers or audiences.
     */
    @Test
    void theJwtTestHelperSkipsTheDecoder() {
        MvcTestResult result = shop.mvc.get().uri("/orders/ord-1")
                .with(jwt().jwt(token -> token.subject("c-42").issuer("https://login.attacker.example"))
                        .authorities(new SimpleGrantedAuthority("SCOPE_orders:read")))
                .exchange();

        assertThat(result).hasStatusOk();
    }
    // endregion mock-jwt

    // region csrf
    /** The same chain without .csrf(csrf -> csrf.disable()). */
    @Configuration(proxyBeanMethods = false)
    @EnableWebSecurity
    static class CsrfLeftOn {

        @Bean
        SecurityFilterChain api(HttpSecurity http, JwtDecoder decoder) throws Exception {
            http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                    .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.decoder(decoder)));
            return http.build();
        }

        @Bean
        JwtDecoder jwtDecoder(TokenSettings settings) {
            return new SecurityConfig().jwtDecoder(settings);
        }
    }

    /** A request with a bearer token skips the CSRF check. One with no token fails it first: 403, not 401. */
    @Test
    void withCsrfOnAPostWithNoTokenIs403NotA401() {
        try (TestShop csrf = TestShop.start(CsrfLeftOn.class, ShopController.class, AccessDeniedAdvice.class)) {
            assertThat(csrf.mvc.post().uri("/orders/ord-1/refund").exchange()).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(csrf.mvc.get().uri("/orders/ord-1").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
            assertThat(csrf.post("/orders/ord-1/refund", TestTokens.staff())).hasStatusOk();
        }
    }
    // endregion csrf
}
