package dev.commercepath.spring.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

// region tokens
/**
 * Plays the authorization server: it makes an RSA key pair when the tests start, signs real tokens with it and
 * publishes the public half as a JWK set on a local port. No key file is checked in.
 */
public final class TestTokens {

    public static final String ISSUER = "https://login.example.com";
    public static final String AUDIENCE = "https://api.example.com/shop";
    static final String KEY_ID = "shop-key-1";

    private static final RSAKey KEY = rsaKey(KEY_ID);
    private static final RSAKey STRANGER = rsaKey(KEY_ID);   // someone else's key, even claiming the same id

    private static HttpServer jwksServer;

    private TestTokens() {}

    /** Where the public keys are published, as an authorization server does. */
    public static synchronized String jwksUri() {
        if (jwksServer == null) {
            jwksServer = publish(new JWKSet(KEY.toPublicJWK()).toString());
        }
        return "http://localhost:" + jwksServer.getAddress().getPort() + "/.well-known/jwks.json";
    }

    /** A valid token for customer c-42, allowed to read orders. Change any claim with the customizer. */
    public static String customer(Consumer<JwtClaimsSet.Builder> changes) {
        return sign(KEY, "JWT", claims -> {
            Instant now = Instant.now();
            claims.issuer(ISSUER)
                    .audience(List.of(AUDIENCE))
                    .subject("c-42")
                    .claim("scope", "orders:read")
                    .issuedAt(now)
                    .expiresAt(now.plus(Duration.ofMinutes(5)))
                    .id(UUID.randomUUID().toString());
            changes.accept(claims);
        });
    }

    public static String customer() {
        return customer(claims -> {});
    }

    /** A member of staff who may also refund orders. */
    static String staff() {
        return customer(claims -> claims.subject("staff-7").claim("scope", "orders:read orders:refund"));
    }
    // endregion tokens

    /** Every claim right, but signed with a key the authorization server never published. */
    static String signedByStranger() {
        return sign(STRANGER, "JWT", claims -> claims.issuer(ISSUER).audience(List.of(AUDIENCE)).subject("c-42")
                .claim("scope", "orders:read").expiresAt(Instant.now().plus(Duration.ofMinutes(5))));
    }

    /**
     * Algorithm confusion: signed with HMAC, using the public key, which anyone can download, as the secret. A
     * decoder that trusted the alg header and used the key it holds for HMAC would accept it.
     */
    static String hmacWithThePublicKey() {
        SecretKey secret;
        try {
            secret = new SecretKeySpec(KEY.toRSAPublicKey().getEncoded(), "HmacSHA256");
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withSecretKey(secret).algorithm(MacAlgorithm.HS256)
                .jwkPostProcessor(jwk -> jwk.keyID(KEY_ID)).build();   // claims to be the published key
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(ISSUER).audience(List.of(AUDIENCE)).subject("c-42")
                .claim("scope", "orders:read").issuedAt(now).expiresAt(now.plus(Duration.ofMinutes(5))).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).keyId(KEY_ID).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** A token with the header type RFC 9068 asks for, at+jwt, and otherwise valid. */
    static String typed(String type) {
        Instant now = Instant.now();
        return sign(KEY, type, claims -> claims.issuer(ISSUER).audience(List.of(AUDIENCE)).subject("c-42")
                .claim("scope", "orders:read").issuedAt(now).expiresAt(now.plus(Duration.ofMinutes(5))));
    }

    /** The classic forgery: no signature at all, and a header that says that is fine. */
    static String unsigned() {
        long exp = Instant.now().plus(Duration.ofMinutes(5)).getEpochSecond();
        String header = "{\"alg\":\"none\",\"typ\":\"JWT\"}";
        String claims = "{\"iss\":\"" + ISSUER + "\",\"aud\":\"" + AUDIENCE + "\",\"sub\":\"c-42\","
                + "\"scope\":\"orders:read\",\"exp\":" + exp + "}";
        return base64(header) + "." + base64(claims) + ".";
    }

    private static String sign(RSAKey key, String type, Consumer<JwtClaimsSet.Builder> claims) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder();
        claims.accept(builder);
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(key.getKeyID()).type(type).build();
        return encoder.encode(JwtEncoderParameters.from(header, builder.build())).getTokenValue();
    }

    private static RSAKey rsaKey(String keyId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID(keyId)
                    .build();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer publish(String jwks) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/.well-known/jwks.json", exchange -> {
                byte[] body = jwks.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();   // stops with the test JVM
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String base64(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
