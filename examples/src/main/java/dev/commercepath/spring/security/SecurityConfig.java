package dev.commercepath.spring.security;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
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
import org.springframework.security.web.SecurityFilterChain;

/**
 * An API that accepts OAuth 2.0 access tokens in JWT format. It is a resource server: it never sees a
 * password. It checks each token itself, using the authorization server's published public keys.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // region chain
    @Bean
    SecurityFilterChain api(HttpSecurity http, JwtDecoder decoder) throws Exception {
        http.authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/products/**").permitAll()
                        .requestMatchers("/orders/**").hasAuthority("SCOPE_orders:read")
                        .anyRequest().authenticated())   // deny by default: a new endpoint needs a token
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.decoder(decoder)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // No cookie or session identifies the caller, so a browser cannot be tricked into sending the
                // token. CSRF protection has nothing to protect here.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }
    // endregion chain

    // region decoder
    /**
     * Checks the signature with the issuer's public keys, fetched from its JWK set and cached. Then checks the
     * claims: the defaults test exp and nbf when present, and we add the issuer, the audience, and that exp is
     * there at all.
     */
    @Bean
    JwtDecoder jwtDecoder(TokenSettings settings) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(settings.jwkSetUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)   // the one algorithm our issuer signs with
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(
                new JwtIssuerValidator(settings.issuer()),
                new JwtAudienceValidator(settings.audience()),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull))));
        return decoder;
    }
    // endregion decoder
}
