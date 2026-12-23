package com.arc_e_tect.mfa.framework.infrastructure.outbound.http;

import com.arc_e_tect.mfa.framework.domain.exception.BadUpstreamResponseException;
import com.arc_e_tect.mfa.framework.domain.exception.UpstreamTimeoutException;
import com.arc_e_tect.mfa.framework.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.mfa.framework.domain.model.InnerToken;
import com.arc_e_tect.mfa.framework.domain.model.UserToken;
import com.arc_e_tect.mfa.framework.infrastructure.config.OutboundHttpClients;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Date;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The token exchange (RFC 8693) at the Authorization Service, and the check of the inner token it
 * hands out, against a stand-in for the Authorization Service: its signature, expiry, type, issuer and
 * audience (#174).
 */
@DisplayName("AuthorizationServiceAdapter")
class AuthorizationServiceAdapterTest {

    private static final String TOKEN = "/token";
    private static final String KEYS = "/keys";
    // Only requests through the MFA's own client for the Authorization Service carry this header
    private static final String VIA = "X-Via";
    private static final String MFA_CLIENT = "the-mfa-client";
    private static final UserToken USER_TOKEN = new UserToken("user-1", Instant.now().plusSeconds(600), "jdoe");
    private static final JOSEObjectType ACCESS_TOKEN = new JOSEObjectType("at+jwt");
    private static final String ISSUER = "https://authz.example.com";
    private static final String AUDIENCE = "microservice";
    private static final List<String> ACCESS_TOKENS_ONLY = List.of("at+jwt");

    private final WireMockServer authorizationService = new WireMockServer(wireMockConfig().dynamicPort());
    private RSAKey key;

    @BeforeEach
    void start() throws Exception {
        authorizationService.start();
        key = new RSAKeyGenerator(2048).keyID("key-1").generate();
        authorizationService.stubFor(get(KEYS).withHeader(VIA, equalTo(MFA_CLIENT))
                .willReturn(okJson(new JWKSet(key.toPublicJWK()).toString())));
    }

    @AfterEach
    void stop() {
        authorizationService.stop();
    }

    @Test
    @DisplayName("exchanges the user token for an inner token, through the MFA's client, with its claims")
    void exchanges() throws Exception {
        Instant expires = Instant.now().plusSeconds(300).truncatedTo(ChronoUnit.SECONDS);
        answer(innerToken(ACCESS_TOKEN, expires), 600);

        InnerToken token = adapter().swapForInnerToken(USER_TOKEN);

        assertThat(token.claims()).containsEntry("sub", "jdoe").containsEntry("scope", "persons:read");
        assertThat(token.expiresAt()).isEqualTo(expires);
        authorizationService.verify(postRequestedFor(urlEqualTo(TOKEN))
                .withHeader(VIA, equalTo(MFA_CLIENT))
                .withFormParam("grant_type", equalTo("urn:ietf:params:oauth:grant-type:token-exchange"))
                .withFormParam("subject_token", equalTo("user-1"))
                .withFormParam("subject_token_type", equalTo("urn:ietf:params:oauth:token-type:access_token"))
                .withFormParam("audience", equalTo(AUDIENCE)));
    }

    @Test
    @DisplayName("expires when the answer says, when that is earlier than the token says")
    void expiresAsTheAnswerSays() throws Exception {
        answer(innerToken(ACCESS_TOKEN, Instant.now().plusSeconds(3600)), 60);

        Instant expected = Instant.now().plusSeconds(60);
        assertThat(adapter().swapForInnerToken(USER_TOKEN).expiresAt())
                .isBetween(expected.minusSeconds(5), expected.plusSeconds(5));
    }

    @Test
    @DisplayName("expires when the token says, when the answer doesn't say")
    void expiresAsTheTokenSays() throws Exception {
        Instant expires = Instant.now().plusSeconds(300).truncatedTo(ChronoUnit.SECONDS);
        authorizationService.stubFor(post(TOKEN).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer",
                 "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}"""
                .formatted(innerToken(ACCESS_TOKEN, expires)))));

        assertThat(adapter().swapForInnerToken(USER_TOKEN).expiresAt()).isEqualTo(expires);
    }

    @Test
    @DisplayName("refuses a token without a type → 502")
    void withoutTokenType() throws Exception {
        answer(innerToken(null, Instant.now().plusSeconds(300)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token of another type, such as an ID token → 502")
    void otherTokenType() throws Exception {
        answer(innerToken(new JOSEObjectType("id+jwt"), Instant.now().plusSeconds(300)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token of the type JWT, which doesn't say it is an access token, by default → 502")
    void plainJwtByDefault() throws Exception {
        answer(innerToken(JOSEObjectType.JWT, Instant.now().plusSeconds(300)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("accepts the types that are configured, such as JWT, but never a token without a type")
    void configuredTokenTypes() throws Exception {
        AuthorizationServiceAdapter adapter = adapter(ISSUER, List.of("JWT"));

        answer(innerToken(JOSEObjectType.JWT, Instant.now().plusSeconds(300)), 600);
        assertThat(adapter.swapForInnerToken(USER_TOKEN).claims()).containsEntry("sub", "jdoe");

        answer(innerToken(null, Instant.now().plusSeconds(300)), 600);
        assertThatThrownBy(() -> adapter.swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token without an issuer → 502")
    void withoutIssuer() throws Exception {
        answer(sign(key, ACCESS_TOKEN, Instant.now().plusSeconds(300), null, List.of(AUDIENCE)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token of another issuer → 502")
    void otherIssuer() throws Exception {
        answer(sign(key, ACCESS_TOKEN, Instant.now().plusSeconds(300), "https://other.example.com", List.of(AUDIENCE)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token without an audience → 502")
    void withoutAudience() throws Exception {
        answer(sign(key, ACCESS_TOKEN, Instant.now().plusSeconds(300), ISSUER, null), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token for another service → 502")
    void otherAudience() throws Exception {
        answer(sign(key, ACCESS_TOKEN, Instant.now().plusSeconds(300), ISSUER, List.of("other-service")), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("accepts a token for several services, the configured one among them")
    void severalAudiences() throws Exception {
        answer(sign(key, ACCESS_TOKEN, Instant.now().plusSeconds(300), ISSUER, List.of("other-service", AUDIENCE)), 600);

        assertThat(adapter().swapForInnerToken(USER_TOKEN).claims()).containsEntry("sub", "jdoe");
    }

    @Test
    @DisplayName("refuses a token that has expired → 502")
    void expiredToken() throws Exception {
        answer(innerToken(ACCESS_TOKEN, Instant.now().minusSeconds(600)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token that the Authorization Service's keys didn't sign → 502")
    void otherKey() throws Exception {
        RSAKey other = new RSAKeyGenerator(2048).keyID("key-1").generate();
        answer(sign(other, ACCESS_TOKEN, Instant.now().plusSeconds(300), ISSUER, List.of(AUDIENCE)), 600);

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("the Authorization Service refuses the exchange → 502")
    void refused() {
        authorizationService.stubFor(post(TOKEN).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json").withBody("{\"error\":\"invalid_grant\"}")));

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("the Authorization Service can't be reached → 503")
    void unreachable() {
        AuthorizationServiceAdapter adapter = adapter();
        authorizationService.stop();

        assertThatThrownBy(() -> adapter.swapForInnerToken(USER_TOKEN))
                .isInstanceOf(UpstreamUnavailableException.class);
    }

    @Test
    @DisplayName("the Authorization Service doesn't answer in time → 504")
    void timeout() throws Exception {
        authorizationService.stubFor(post(TOKEN).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":600}"""
                .formatted(innerToken(ACCESS_TOKEN, Instant.now().plusSeconds(300)))).withFixedDelay(2000)));

        assertThatThrownBy(() -> adapter().swapForInnerToken(USER_TOKEN))
                .isInstanceOf(UpstreamTimeoutException.class);
    }

    private void answer(String innerToken, int expiresIn) {
        authorizationService.stubFor(post(TOKEN).withHeader(VIA, equalTo(MFA_CLIENT)).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":%d,
                 "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}"""
                .formatted(innerToken, expiresIn))));
    }

    // From the Authorization Service, for the configured audience
    private String innerToken(JOSEObjectType type, Instant expires) throws Exception {
        return sign(key, type, expires, ISSUER, List.of(AUDIENCE));
    }

    private static String sign(RSAKey signingKey, JOSEObjectType type, Instant expires, String issuer,
                               List<String> audience) throws Exception {
        JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID());
        if (type != null) {
            header.type(type);
        }
        SignedJWT jwt = new SignedJWT(header.build(), new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject("jdoe")
                .claim("scope", "persons:read")
                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                .expirationTime(Date.from(expires))
                .build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }

    private AuthorizationServiceAdapter adapter() {
        return adapter(ISSUER, ACCESS_TOKENS_ONLY);
    }

    // As the MFA builds it: the client of the Authorization Service, here with a short read timeout, and
    // what the inner token must be
    private AuthorizationServiceAdapter adapter(String issuer, Collection<String> tokenTypes) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("settings", HttpClientSettings.defaults().withRedirects(HttpRedirects.DONT_FOLLOW)
                .withTimeouts(Duration.ofSeconds(2), Duration.ofMillis(500)));
        OutboundHttpClients httpClients = new OutboundHttpClients(beans.getBeanProvider(HttpClientSettings.class),
                beans.getBeanProvider(HttpServiceClientProperties.class), beans.getBeanProvider(SslBundles.class));
        WebClient webClient = WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClients.client(OutboundHttpClients.AUTHORIZATION_SERVICE)))
                .defaultHeader(VIA, MFA_CLIENT)
                .build();
        ClientRegistration registration = ClientRegistration.withRegistrationId("authz")
                .clientId("an-mfa")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE)
                .tokenUri(authorizationService.baseUrl() + TOKEN)
                .jwkSetUri(authorizationService.baseUrl() + KEYS)
                .build();
        return new AuthorizationServiceAdapter(webClient, registration, issuer, AUDIENCE, tokenTypes);
    }
}
