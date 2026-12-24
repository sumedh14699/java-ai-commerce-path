package dev.commercepath.spring.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class SecurityConfigTest {

    static TestShop shop;

    @BeforeAll
    static void start() {
        shop = TestShop.start(SecurityConfig.class, ShopController.class, AccessDeniedAdvice.class);
    }

    @AfterAll
    static void stop() {
        shop.close();
    }

    // region accepted
    @Test
    void aValidTokenReadsTheCustomersOrder() {
        assertThat(shop.get("/orders/ord-1", TestTokens.customer())).hasStatusOk()
                .bodyJson().isLenientlyEqualTo("""
                        {"id": "ord-1", "customerId": "c-42", "status": "PLACED"}
                        """);
    }

    @Test
    void productsNeedNoToken() {
        assertThat(shop.mvc.get().uri("/products/RUN-9")).hasStatusOk();
    }
    // endregion accepted

    // region no-token
    @Test
    void noTokenIs401WithABearerChallenge() {
        MvcTestResult result = shop.mvc.get().uri("/orders/ord-1").exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result.getResponse().getHeader("WWW-Authenticate")).startsWith("Bearer");
    }

    /** Spring Security 7 also links to RFC 9728 metadata about this API, served without a token. */
    @Test
    void theChallengeLinksToTheProtectedResourceMetadata() {
        MvcTestResult result = shop.mvc.get().uri("/orders/ord-1").exchange();
        assertThat(result.getResponse().getHeader("WWW-Authenticate"))
                .isEqualTo("Bearer resource_metadata=\"http://localhost/.well-known/oauth-protected-resource\"");

        assertThat(shop.mvc.get().uri("/.well-known/oauth-protected-resource")).hasStatusOk()
                .bodyJson().isLenientlyEqualTo("""
                        {"resource": "http://localhost", "bearer_methods_supported": ["header"]}
                        """);
    }

    @Test
    void anEndpointNobodyListedStillNeedsAToken() {
        assertThat(shop.mvc.get().uri("/admin/reports").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }
    // endregion no-token

    // region rejected
    @Test
    void aTokenSignedWithAnotherKeyIs401() {
        assertRejected(TestTokens.signedByStranger());
    }

    @Test
    void aTokenFromAnotherIssuerIs401() {
        assertRejected(TestTokens.customer(claims -> claims.issuer("https://login.attacker.example")));
    }

    @Test
    void aTokenForAnotherApiIs401() {
        assertRejected(TestTokens.customer(claims -> claims.audience(List.of("https://api.example.com/payments"))));
    }

    @Test
    void aTokenThatExpiredFiveMinutesAgoIs401() {
        Instant now = Instant.now();
        assertRejected(TestTokens.customer(claims -> claims
                .issuedAt(now.minus(Duration.ofMinutes(20)))
                .expiresAt(now.minus(Duration.ofMinutes(5)))));
    }

    @Test
    void aTokenWithNoExpiryIs401() {
        assertRejected(TestTokens.customer(claims -> claims.claims(all -> all.remove("exp"))));
    }

    @Test
    void anUnsignedTokenIs401() {
        assertRejected(TestTokens.unsigned());
    }

    @Test
    void anHmacTokenSignedWithThePublicKeyIs401() {
        assertRejected(TestTokens.hmacWithThePublicKey());
    }

    private static void assertRejected(String token) {
        MvcTestResult result = shop.get("/orders/ord-1", token);

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result.getResponse().getHeader("WWW-Authenticate")).startsWith("Bearer error=\"invalid_token\"");
    }
    // endregion rejected

    // region scope
    @Test
    void aValidTokenWithoutTheScopeIs403() {
        MvcTestResult result = shop.get("/orders/ord-1", TestTokens.customer(claims -> claims.claim("scope", "profile")));

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result.getResponse().getHeader("WWW-Authenticate")).contains("error=\"insufficient_scope\"");
    }
    // endregion scope
}
