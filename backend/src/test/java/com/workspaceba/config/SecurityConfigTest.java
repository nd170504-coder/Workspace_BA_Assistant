package com.workspaceba.config;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SecurityConfigTest {

    private static final String ISSUER = "https://example.supabase.co/auth/v1";
    private static final String SUBJECT = "5e0fdcac-9371-4dc0-9bb2-3fcb366cff1c";
    private ECKey signingKey;
    private HttpServer server;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() throws Exception {
        signingKey = new ECKeyGenerator(Curve.P_256).keyID("test-key").generate();
        byte[] jwks = new JWKSet(signingKey.toPublicJWK()).toString()
                .getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwks.length);
            try (var body = exchange.getResponseBody()) {
                body.write(jwks);
            }
        });
        server.start();
        decoder = new SecurityConfig().jwtDecoder(
                ISSUER, "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks");
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(SUBJECT)
                .audience("authenticated")
                .issueTime(Date.from(now.minusSeconds(10)))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("role", "authenticated")
                .claim("email", "member@example.com");
    }

    private String sign(JWTClaimsSet claims) throws JOSEException {
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("test-key").build(), claims);
        token.sign(new ECDSASigner(signingKey));
        return token.serialize();
    }

    @Test
    void acceptsValidEs256AccessToken() throws Exception {
        assertEquals(SUBJECT, decoder.decode(sign(claims().build())).getSubject());
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        String token = sign(claims().issuer("https://attacker.example/auth/v1").build());
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsWrongAudience() throws Exception {
        String token = sign(claims().audience("another-api").build());
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        String token = sign(claims()
                .issueTime(Date.from(Instant.now().minusSeconds(1200)))
                .expirationTime(Date.from(Instant.now().minusSeconds(600))).build());
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsMissingExpiration() throws Exception {
        String token = sign(claims().expirationTime(null).build());
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsMissingSubject() throws Exception {
        String token = sign(claims().subject(null).build());
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsAnonymousAndNonUserTokens() throws Exception {
        for (JWTClaimsSet claims : List.of(
                claims().claim("is_anonymous", true).build(),
                claims().claim("role", "service_role").build())) {
            String token = sign(claims);
            assertThrows(JwtException.class, () -> decoder.decode(token));
        }
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() throws Exception {
        ECKey otherKey = new ECKeyGenerator(Curve.P_256).generate();
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("test-key").build(),
                claims().build());
        token.sign(new ECDSASigner(otherKey));
        assertThrows(JwtException.class, () -> decoder.decode(token.serialize()));
    }

    @Test
    void rejectsHs256EvenWithMatchingKeyId() throws Exception {
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256).keyID("test-key").build(),
                claims().build());
        token.sign(new MACSigner(new byte[32]));
        assertThrows(JwtException.class, () -> decoder.decode(token.serialize()));
    }
}
