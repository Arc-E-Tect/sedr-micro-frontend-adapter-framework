package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.OutboundHttpClients;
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
import java.util.Date;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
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
 * hands out, against a stand-in for the Authorization Service.
 */
@DisplayName("AuthorizationServiceAdapter")
class AuthorizationServiceAdapterTest {

    private static final String TOKEN = "/token";
    private static final String KEYS = "/keys";
    // Only requests through the MFA's own client for the Authorization Service carry this header
    private static final String VIA = "X-Via";
    private static final String MFA_CLIENT = "the-mfa-client";
    private static final UserToken USER_TOKEN = new UserToken("user-1", Instant.now().plusSeconds(600), "jdoe");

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
        answer(innerToken(JOSEObjectType.JWT, expires), 600);

        InnerToken token = adapter(null).swapForInnerToken(USER_TOKEN);

        assertThat(token.claims()).containsEntry("sub", "jdoe").containsEntry("scope", "persons:read");
        assertThat(token.expiresAt()).isEqualTo(expires);
        authorizationService.verify(postRequestedFor(urlEqualTo(TOKEN))
                .withHeader(VIA, equalTo(MFA_CLIENT))
                .withFormParam("grant_type", equalTo("urn:ietf:params:oauth:grant-type:token-exchange"))
                .withFormParam("subject_token", equalTo("user-1"))
                .withFormParam("subject_token_type", equalTo("urn:ietf:params:oauth:token-type:access_token"))
                .withFormParam("audience", absent()));
    }

    @Test
    @DisplayName("asks for an inner token for the configured audience")
    void audience() throws Exception {
        answer(innerToken(JOSEObjectType.JWT, Instant.now().plusSeconds(300)), 600);

        adapter("microservice").swapForInnerToken(USER_TOKEN);

        authorizationService.verify(postRequestedFor(urlEqualTo(TOKEN)).withFormParam("audience", equalTo("microservice")));
    }

    @Test
    @DisplayName("expires when the answer says, when that is earlier than the token says")
    void expiresAsTheAnswerSays() throws Exception {
        answer(innerToken(JOSEObjectType.JWT, Instant.now().plusSeconds(3600)), 60);

        Instant expected = Instant.now().plusSeconds(60);
        assertThat(adapter(null).swapForInnerToken(USER_TOKEN).expiresAt())
                .isBetween(expected.minusSeconds(5), expected.plusSeconds(5));
    }

    @Test
    @DisplayName("expires when the token says, when the answer doesn't say")
    void expiresAsTheTokenSays() throws Exception {
        Instant expires = Instant.now().plusSeconds(300).truncatedTo(ChronoUnit.SECONDS);
        authorizationService.stubFor(post(TOKEN).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer",
                 "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}"""
                .formatted(innerToken(JOSEObjectType.JWT, expires)))));

        assertThat(adapter(null).swapForInnerToken(USER_TOKEN).expiresAt()).isEqualTo(expires);
    }

    @Test
    @DisplayName("accepts the type of an access token (RFC 9068), and a token without a type")
    void tokenTypes() throws Exception {
        answer(innerToken(new JOSEObjectType("at+jwt"), Instant.now().plusSeconds(300)), 600);
        assertThat(adapter(null).swapForInnerToken(USER_TOKEN).claims()).containsEntry("sub", "jdoe");

        answer(innerToken(null, Instant.now().plusSeconds(300)), 600);
        assertThat(adapter(null).swapForInnerToken(USER_TOKEN).claims()).containsEntry("sub", "jdoe");
    }

    @Test
    @DisplayName("refuses a token of another type, such as an ID token → 502")
    void otherTokenType() throws Exception {
        answer(innerToken(new JOSEObjectType("id+jwt"), Instant.now().plusSeconds(300)), 600);

        assertThatThrownBy(() -> adapter(null).swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token that has expired → 502")
    void expiredToken() throws Exception {
        answer(innerToken(JOSEObjectType.JWT, Instant.now().minusSeconds(600)), 600);

        assertThatThrownBy(() -> adapter(null).swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("refuses a token that the Authorization Service's keys didn't sign → 502")
    void otherKey() throws Exception {
        RSAKey other = new RSAKeyGenerator(2048).keyID("key-1").generate();
        answer(sign(other, JOSEObjectType.JWT, Instant.now().plusSeconds(300)), 600);

        assertThatThrownBy(() -> adapter(null).swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("the Authorization Service refuses the exchange → 502")
    void refused() {
        authorizationService.stubFor(post(TOKEN).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json").withBody("{\"error\":\"invalid_grant\"}")));

        assertThatThrownBy(() -> adapter(null).swapForInnerToken(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    @Test
    @DisplayName("the Authorization Service can't be reached → 503")
    void unreachable() {
        AuthorizationServiceAdapter adapter = adapter(null);
        authorizationService.stop();

        assertThatThrownBy(() -> adapter.swapForInnerToken(USER_TOKEN))
                .isInstanceOf(UpstreamUnavailableException.class);
    }

    @Test
    @DisplayName("the Authorization Service doesn't answer in time → 504")
    void timeout() throws Exception {
        authorizationService.stubFor(post(TOKEN).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":600}"""
                .formatted(innerToken(JOSEObjectType.JWT, Instant.now().plusSeconds(300)))).withFixedDelay(2000)));

        assertThatThrownBy(() -> adapter(null).swapForInnerToken(USER_TOKEN))
                .isInstanceOf(UpstreamTimeoutException.class);
    }

    private void answer(String innerToken, int expiresIn) {
        authorizationService.stubFor(post(TOKEN).withHeader(VIA, equalTo(MFA_CLIENT)).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":%d,
                 "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}"""
                .formatted(innerToken, expiresIn))));
    }

    private String innerToken(JOSEObjectType type, Instant expires) throws Exception {
        return sign(key, type, expires);
    }

    private static String sign(RSAKey signingKey, JOSEObjectType type, Instant expires) throws Exception {
        JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID());
        if (type != null) {
            header.type(type);
        }
        SignedJWT jwt = new SignedJWT(header.build(), new JWTClaimsSet.Builder()
                .subject("jdoe")
                .claim("scope", "persons:read")
                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                .expirationTime(Date.from(expires))
                .build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }

    // As the MFA builds it: the client of the Authorization Service, here with a short read timeout
    private AuthorizationServiceAdapter adapter(String audience) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("settings", new HttpClientSettings(HttpRedirects.DONT_FOLLOW, Duration.ofSeconds(2),
                Duration.ofMillis(500), null));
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
        return new AuthorizationServiceAdapter(webClient, registration, audience);
    }
}
