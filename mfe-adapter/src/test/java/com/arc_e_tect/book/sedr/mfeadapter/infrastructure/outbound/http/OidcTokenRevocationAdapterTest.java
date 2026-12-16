package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.BasicCredentials;
import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Token revocation (RFC 7009) at the endpoint that the provider's discovery document names.
 */
@DisplayName("OidcTokenRevocationAdapter")
class OidcTokenRevocationAdapterTest {

    private static final String REVOKE = "/endpoints/revoke";
    private static final String CLIENT = "a-client";
    private static final String CREDENTIAL = "a-credential";
    private static final UserToken USER_TOKEN =
            new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe");
    private static final UserToken WITH_REFRESH_TOKEN =
            new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe", "a-refresh-token");

    private final WireMockServer provider = new WireMockServer(wireMockConfig().dynamicPort());

    @BeforeEach
    void startProvider() {
        provider.start();
    }

    @AfterEach
    void stopProvider() {
        provider.stop();
    }

    @Test
    @DisplayName("revokes the token, with the client's credentials in the Authorization header")
    void clientSecretBasic() {
        provider.stubFor(post(REVOKE).willReturn(ok()));

        adapter(ClientAuthenticationMethod.CLIENT_SECRET_BASIC).revoke(USER_TOKEN);

        provider.verify(1, postRequestedFor(urlEqualTo(REVOKE))
                .withBasicAuth(new BasicCredentials(CLIENT, CREDENTIAL))
                .withFormParam("token", equalTo("user-token"))
                .withFormParam("token_type_hint", equalTo("access_token"))
                .withFormParam("client_secret", absent()));
    }

    @Test
    @DisplayName("sends the client's credentials in the form when the client is configured so")
    void clientSecretPost() {
        provider.stubFor(post(REVOKE).willReturn(ok()));

        adapter(ClientAuthenticationMethod.CLIENT_SECRET_POST).revoke(USER_TOKEN);

        provider.verify(1, postRequestedFor(urlEqualTo(REVOKE))
                .withHeader("Authorization", absent())
                .withFormParam("token", equalTo("user-token"))
                .withFormParam("client_id", equalTo(CLIENT))
                .withFormParam("client_secret", equalTo(CREDENTIAL)));
    }

    @Test
    @DisplayName("sends only the client id for a public client")
    void publicClient() {
        provider.stubFor(post(REVOKE).willReturn(ok()));

        adapter(ClientAuthenticationMethod.NONE).revoke(USER_TOKEN);

        provider.verify(1, postRequestedFor(urlEqualTo(REVOKE))
                .withHeader("Authorization", absent())
                .withFormParam("client_id", equalTo(CLIENT))
                .withFormParam("client_secret", absent()));
    }

    @Test
    @DisplayName("revokes the refresh token too, and first: with it, somebody could get new tokens")
    void refreshToken() {
        provider.stubFor(post(REVOKE).willReturn(ok()));

        adapter(ClientAuthenticationMethod.CLIENT_SECRET_BASIC).revoke(WITH_REFRESH_TOKEN);

        assertThat(revokedTokens()).containsExactly("refresh_token a-refresh-token", "access_token user-token");
    }

    @Test
    @DisplayName("tries to revoke the access token when revoking the refresh token fails, and then raises that failure")
    void refreshTokenFails() {
        provider.stubFor(post(REVOKE).willReturn(ok()));
        provider.stubFor(post(REVOKE).withFormParam("token_type_hint", equalTo("refresh_token"))
                .willReturn(aResponse().withStatus(503)));
        OidcTokenRevocationAdapter adapter = adapter(ClientAuthenticationMethod.CLIENT_SECRET_BASIC);

        assertThatThrownBy(() -> adapter.revoke(WITH_REFRESH_TOKEN)).isInstanceOf(BadUpstreamResponseException.class);

        assertThat(revokedTokens()).containsExactly("refresh_token a-refresh-token", "access_token user-token");
    }

    private List<String> revokedTokens() {
        return provider.findAll(postRequestedFor(urlEqualTo(REVOKE))).stream()
                .map(request -> request.formParameter("token_type_hint").firstValue()
                        + " " + request.formParameter("token").firstValue())
                .toList();
    }

    @Test
    @DisplayName("does nothing when the provider has no revocation endpoint: it is optional")
    void noRevocationEndpoint() {
        adapter(registration(ClientAuthenticationMethod.CLIENT_SECRET_BASIC, Map.of())).revoke(USER_TOKEN);

        provider.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("the provider answers with an error status → BadUpstreamResponseException")
    void errorStatus() {
        provider.stubFor(post(REVOKE).willReturn(aResponse().withStatus(503)));
        OidcTokenRevocationAdapter adapter = adapter(ClientAuthenticationMethod.CLIENT_SECRET_BASIC);

        assertThatThrownBy(() -> adapter.revoke(USER_TOKEN))
                .isInstanceOf(BadUpstreamResponseException.class)
                .hasMessage("The OIDC provider returned an unusable response");
    }

    @Test
    @DisplayName("the provider cannot be reached → UpstreamUnavailableException")
    void unreachable() {
        provider.stubFor(post(REVOKE).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        OidcTokenRevocationAdapter adapter = adapter(ClientAuthenticationMethod.CLIENT_SECRET_BASIC);

        assertThatThrownBy(() -> adapter.revoke(USER_TOKEN))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("The OIDC provider is unavailable");
    }

    private OidcTokenRevocationAdapter adapter(ClientAuthenticationMethod method) {
        return adapter(registration(method,
                Map.of("revocation_endpoint", provider.baseUrl() + REVOKE)));
    }

    private static OidcTokenRevocationAdapter adapter(ClientRegistration registration) {
        return new OidcTokenRevocationAdapter(WebClient.create(),
                new InMemoryClientRegistrationRepository(registration));
    }

    private static ClientRegistration registration(ClientAuthenticationMethod method, Map<String, Object> metadata) {
        return ClientRegistration.withRegistrationId("oidc")
                .clientId(CLIENT)
                .clientSecret(CREDENTIAL)
                .clientAuthenticationMethod(method)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://mfe.example.com/auth/callback")
                .scope("openid")
                .authorizationUri("https://idp.example.com/authorize")
                .tokenUri("https://idp.example.com/token")
                .providerConfigurationMetadata(metadata)
                .build();
    }
}
