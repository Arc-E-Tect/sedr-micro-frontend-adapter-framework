package com.arc_e_tect.book.sedr.familyties;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

/**
 * An Authorization Service for tests: it signs inner tokens (RFC 9068), and WireMock
 * publishes the key that checks them, over HTTP or, with {@link #overMutualTls}, only to a client
 * with a certificate that it trusts.
 */
final class StubAuthorizationService {

    static final String ISSUER = "https://authz.example.com";
    static final String AUDIENCE = "family-ties";

    private static final String KEYS = "/keys";

    private final WireMockServer server;
    private final boolean https;
    private RSAKey signingKey = newKey();

    StubAuthorizationService() {
        this(new WireMockServer(wireMockConfig().dynamicPort()), false);
    }

    private StubAuthorizationService(WireMockServer server, boolean https) {
        this.server = server;
        this.https = https;
    }

    /** Over HTTPS only, with the certificate for localhost, to a client with the client certificate. */
    static StubAuthorizationService overMutualTls(TestCertificates certificates) {
        return new StubAuthorizationService(new WireMockServer(wireMockConfig()
                .httpDisabled(true)
                .dynamicHttpsPort()
                .keystoreType("PKCS12").keystorePath(certificates.path("server"))
                .keystorePassword(certificates.password()).keyManagerPassword(certificates.password())
                .needClientAuth(true)
                .trustStoreType("PKCS12").trustStorePath(certificates.path("trusts-client"))
                .trustStorePassword(certificates.password())), true);
    }

    /** Starts the service, when it isn't running, and points the microservice to it. */
    void register(DynamicPropertyRegistry registry) {
        if (!server.isRunning()) {
            server.start();
        }
        publishesItsKey();
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> baseUrl() + KEYS);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
        registry.add("spring.security.oauth2.resourceserver.jwt.audiences", () -> AUDIENCE);
    }

    private String baseUrl() {
        return https ? "https://localhost:" + server.httpsPort() : server.baseUrl();
    }

    void stop() {
        server.stop();
    }

    void publishesItsKey() {
        keysAnswer(okJson(new JWKSet(signingKey.toPublicJWK()).toString()));
    }

    void keysAnswer(ResponseDefinitionBuilder answer) {
        server.stubFor(get(urlPathEqualTo(KEYS)).willReturn(answer));
    }

    /** From now on tokens are signed with a key that the microservice hasn't seen. */
    void replacesItsKey() {
        signingKey = newKey();
    }

    /** A valid inner token for a user with these roles. */
    String token(String... roles) {
        return token("at+jwt", claims -> claims.claim("roles", List.of(roles)));
    }

    /** An inner token with another type or other claims than {@link #token(String...)}. */
    String token(String type, UnaryOperator<JWTClaimsSet.Builder> change) {
        return sign(type, change, signingKey);
    }

    /** An inner token that names the service's key, but is signed with another one. */
    String tokenSignedByAnother(String... roles) {
        RSAKey another = new RSAKey.Builder(newKey()).keyID(signingKey.getKeyID()).build();
        return sign("at+jwt", claims -> claims.claim("roles", List.of(roles)), another);
    }

    private static String sign(String type, UnaryOperator<JWTClaimsSet.Builder> change, RSAKey key) {
        Instant now = Instant.now();
        JWTClaimsSet claims = change.apply(new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("jan")
                .claim("client_id", "an-mfa")
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))).build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType(type)).keyID(key.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
