package com.arc_e_tect.mfa.referenceapp;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

/**
 * An Authorization Service for tests: WireMock with a token endpoint that speaks
 * OAuth 2.0 Token Exchange (RFC 8693) and hands out signed inner tokens, and the keys
 * to check them with.
 */
final class StubAuthorizationService {

    static final String CLIENT_ID = "reference-mfa-exchange";
    static final String CLIENT_SECRET = "test-secret";
    /** The issuer that the MFA expects in the inner token, and the stub's tokens name. */
    static final String ISSUER = "https://authz.example.com";
    /** The service that the MFA asks the inner token for, and the stub's tokens are for. */
    static final String AUDIENCE = "family-ties";

    private static final String REGISTRATION = "spring.security.oauth2.client.registration.authorization-service.";
    private static final String PROVIDER = "spring.security.oauth2.client.provider.authorization-service.";
    private static final String TOKEN = "/oauth2/token";
    private static final String KEYS = "/oauth2/keys";

    private final WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());
    private final RSAKey signingKey = rsaKey();
    private final ECKey ellipticCurveKey = ecKey();

    /** Starts the service, when it isn't running, and points the MFA's token exchange to it. */
    void register(DynamicPropertyRegistry registry) {
        if (!server.isRunning()) {
            server.start();
        }
        registry.add(REGISTRATION + "authorization-grant-type", () -> "urn:ietf:params:oauth:grant-type:token-exchange");
        registry.add(REGISTRATION + "client-id", () -> CLIENT_ID);
        registry.add(REGISTRATION + "client-secret", () -> CLIENT_SECRET);
        registry.add(PROVIDER + "token-uri", () -> server.baseUrl() + TOKEN);
        registry.add(PROVIDER + "jwk-set-uri", () -> server.baseUrl() + KEYS);
        registry.add("mfe-adapter.authorization-service.issuer", () -> ISSUER);
        registry.add("mfe-adapter.authorization-service.audience", () -> AUDIENCE);
    }

    void stop() {
        server.stop();
    }

    /** Every endpoint works, and no request has been made. */
    void reset() {
        server.resetAll();
        keysAnswer(okJson(new JWKSet(List.of(signingKey.toPublicJWK(), ellipticCurveKey.toPublicJWK())).toString()));
    }

    void answers(ResponseDefinitionBuilder answer) {
        server.stubFor(post(urlPathEqualTo(TOKEN)).willReturn(answer));
    }

    void keysAnswer(ResponseDefinitionBuilder answer) {
        server.stubFor(get(urlPathEqualTo(KEYS)).willReturn(answer));
    }

    /** The answer of RFC 8693 with this inner token. */
    static ResponseDefinitionBuilder exchanged(String innerToken, Integer expiresIn) {
        return okJson("""
                {"access_token":"%s","token_type":"Bearer",%s
                 "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}""".formatted(innerToken,
                expiresIn == null ? "" : "\"expires_in\":" + expiresIn + ","));
    }

    /** The claims of an inner token for {@code jdoe}, who has two roles, from the issuer, for the audience. */
    static JWTClaimsSet.Builder claims(Integer expiresIn) {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("jdoe")
                .claim("roles", List.of("USER", "READ_WRITE"))
                .expirationTime(expiresIn == null ? null : Date.from(Instant.now().plusSeconds(expiresIn)));
    }

    // An access token (RFC 9068), the only type that the MFA accepts by default
    String signed(JWTClaimsSet claims) {
        return signed(claims, "at+jwt");
    }

    String signed(JWTClaimsSet claims, String type) {
        return sign(claims, type, JWSAlgorithm.RS256, signingKey.getKeyID(), signer(signingKey));
    }

    String signedWithEllipticCurve(JWTClaimsSet claims) {
        try {
            return sign(claims, "at+jwt", JWSAlgorithm.ES256, ellipticCurveKey.getKeyID(), new ECDSASigner(ellipticCurveKey));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Signed with a key that isn't the service's, under the name of one that is. */
    String signedByAnother(JWTClaimsSet claims) {
        return sign(claims, "at+jwt", JWSAlgorithm.RS256, signingKey.getKeyID(), signer(rsaKey()));
    }

    /** Signed with a key whose name is new, so the MFA has to ask for the keys again. */
    static String signedWithNewKey(JWTClaimsSet claims) {
        return sign(claims, "at+jwt", JWSAlgorithm.RS256, "new-key", signer(rsaKey()));
    }

    List<LoggedRequest> exchanges() {
        return server.findAll(postRequestedFor(urlPathEqualTo(TOKEN)));
    }

    private static String sign(JWTClaimsSet claims, String type, JWSAlgorithm algorithm, String keyId, JWSSigner signer) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(keyId)
                    .type(new JOSEObjectType(type)).build(), claims);
            jwt.sign(signer);
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JWSSigner signer(RSAKey key) {
        try {
            return new RSASSASigner(key);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey rsaKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("rsa-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ECKey ecKey() {
        try {
            return new ECKeyGenerator(Curve.P_256).keyID("ec-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
