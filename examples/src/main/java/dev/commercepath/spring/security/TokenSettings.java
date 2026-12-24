package dev.commercepath.spring.security;

import java.util.Objects;

/**
 * Where tokens come from and who they are for. In production these come from configuration: with Spring Boot,
 * spring.security.oauth2.resourceserver.jwt.issuer-uri, jwk-set-uri and audiences.
 *
 * @param issuer the authorization server; every token's iss claim must equal it
 * @param audience this API; every token's aud claim must contain it
 * @param jwkSetUri where the authorization server publishes the public keys that check signatures
 */
public record TokenSettings(String issuer, String audience, String jwkSetUri) {

    public TokenSettings {
        Objects.requireNonNull(issuer, "issuer");
        Objects.requireNonNull(audience, "audience");
        Objects.requireNonNull(jwkSetUri, "jwkSetUri");
    }
}
