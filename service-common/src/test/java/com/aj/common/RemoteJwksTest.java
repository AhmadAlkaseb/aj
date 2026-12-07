package com.aj.common;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import io.javalin.http.ServiceUnavailableResponse;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RemoteJwksTest {
    private HttpServer server;
    private final AtomicReference<String> keys = new AtomicReference<>();
    private final AtomicInteger requests = new AtomicInteger();
    private String jwksUrl;

    @BeforeEach void startProvider() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/keys", exchange -> {
            requests.incrementAndGet();
            String body = keys.get();
            byte[] bytes = (body == null ? "Unavailable" : body).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(body == null ? 503 : 200, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        server.start();
        jwksUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/keys";
    }

    @AfterEach void stopProvider() { server.stop(0); }

    private String token(RSAKey key) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("http://issuer/realms/aj")
            .audience("aj-api").subject("customer")
            .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(120)))
            .claim("typ", "Bearer").build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(key));
        return "Bearer " + jwt.serialize();
    }

    @Test void cachedKeysStillVerifyTokensDuringProviderOutage() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048).keyID("first").generate();
        keys.set(new JWKSet(key.toPublicJWK()).toString());
        var verifier = new AccessTokenVerifier("http://issuer/realms/aj", jwksUrl, "aj-api");
        String authorization = token(key);
        assertEquals("customer", verifier.verify(authorization).getSubject());
        keys.set(null);
        assertEquals("customer", verifier.verify(authorization).getSubject());
        assertEquals(1, requests.get(), "A valid cached key must not require another HTTP request");
    }

    @Test void unknownKeyIdRefreshesTheProviderKeys() throws Exception {
        RSAKey first = new RSAKeyGenerator(2048).keyID("first").generate();
        RSAKey rotated = new RSAKeyGenerator(2048).keyID("rotated").generate();
        keys.set(new JWKSet(first.toPublicJWK()).toString());
        var verifier = new AccessTokenVerifier("http://issuer/realms/aj", jwksUrl, "aj-api");
        verifier.verify(token(first));
        keys.set(new JWKSet(rotated.toPublicJWK()).toString());
        assertEquals("customer", verifier.verify(token(rotated)).getSubject());
        assertEquals(2, requests.get());
    }

    @Test void unavailableProviderWithoutCachedKeysRejectsTheRequest() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048).keyID("first").generate();
        var verifier = new AccessTokenVerifier("http://issuer/realms/aj", jwksUrl, "aj-api");
        String authorization = token(key);
        assertThrows(ServiceUnavailableResponse.class, () -> verifier.verify(authorization));
    }
}
