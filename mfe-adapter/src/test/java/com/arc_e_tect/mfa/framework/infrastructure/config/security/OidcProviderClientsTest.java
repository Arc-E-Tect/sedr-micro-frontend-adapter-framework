package com.arc_e_tect.mfa.framework.infrastructure.config.security;

import com.arc_e_tect.mfa.framework.infrastructure.config.OutboundHttpClients;
import com.arc_e_tect.mfa.framework.infrastructure.outbound.http.UpstreamFailures;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.security.oauth2.client.endpoint.OAuth2RefreshTokenGrantRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * The clients for the OIDC Provider's token and user-info endpoints: with the timeouts of the MFA's
 * client for the provider, and with the provider's errors read as OAuth 2.0 errors.
 */
@DisplayName("OidcProviderClients")
class OidcProviderClientsTest {

    private static final String TOKEN = "/token";
    private static final String USER_INFO = "/userinfo";
    private static final Instant NOW = Instant.now();
    // Made-up values, formatted into the provider's answers
    private static final String NEW_ACCESS = "access-2";
    private static final String NEW_REFRESH = "refresh-2";

    private final WireMockServer provider = new WireMockServer(wireMockConfig().dynamicPort());

    @BeforeEach
    void start() {
        provider.start();
    }

    @AfterEach
    void stop() {
        provider.stop();
    }

    @Test
    @DisplayName("refresh: asks the token endpoint for a new token with the refresh token")
    void refresh() {
        provider.stubFor(post(TOKEN).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":300,"refresh_token":"%s"}"""
                .formatted(NEW_ACCESS, NEW_REFRESH))));

        OAuth2AccessTokenResponse response = OidcProviderClients.refresh(httpClients()).getTokenResponse(refreshRequest());

        assertThat(response.getAccessToken().getTokenValue()).isEqualTo(NEW_ACCESS);
        assertThat(response.getRefreshToken().getTokenValue()).isEqualTo(NEW_REFRESH);
        provider.verify(postRequestedFor(urlEqualTo(TOKEN))
                .withFormParam("grant_type", equalTo("refresh_token"))
                .withFormParam("refresh_token", equalTo("refresh-1")));
    }

    @Test
    @DisplayName("refresh: the provider's error, as an OAuth 2.0 error")
    void refreshRefused() {
        provider.stubFor(post(TOKEN).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json").withBody("{\"error\":\"invalid_grant\"}")));

        Throwable failure = catchThrowable(() -> OidcProviderClients.refresh(httpClients()).getTokenResponse(refreshRequest()));

        assertThat(failure).isInstanceOf(OAuth2AuthorizationException.class);
        assertThat(((OAuth2AuthorizationException) failure).getError().getErrorCode()).isEqualTo("invalid_grant");
    }

    @Test
    @DisplayName("refresh: a provider that doesn't answer in time → a timeout")
    void refreshTimeout() {
        provider.stubFor(post(TOKEN).willReturn(okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":300}""".formatted(NEW_ACCESS))
                .withFixedDelay(2000)));

        Throwable failure = catchThrowable(() -> OidcProviderClients.refresh(httpClients()).getTokenResponse(refreshRequest()));

        assertThat(failure).isNotNull();
        assertThat(UpstreamFailures.isTimeout(failure)).isTrue();
    }

    @Test
    @DisplayName("users: the user, with the claims of the user-info endpoint")
    void user() {
        provider.stubFor(get(USER_INFO).willReturn(okJson("{\"sub\":\"jdoe\",\"name\":\"J. Doe\"}")));

        OidcUser user = OidcProviderClients.users(httpClients()).loadUser(userRequest());

        assertThat(user.getSubject()).isEqualTo("jdoe");
        assertThat(user.getUserInfo().getFullName()).isEqualTo("J. Doe");
    }

    @Test
    @DisplayName("users: the provider's error at the user-info endpoint, as an OAuth 2.0 error")
    void userInfoRefused() {
        provider.stubFor(get(USER_INFO).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json").withBody("{\"error\":\"invalid_request\"}")));

        Throwable failure = catchThrowable(() -> OidcProviderClients.users(httpClients()).loadUser(userRequest()));

        assertThat(failure).hasMessageContaining("Error Code: invalid_request");
    }

    @Test
    @DisplayName("users: a provider that doesn't answer in time → a timeout")
    void userInfoTimeout() {
        provider.stubFor(get(USER_INFO).willReturn(okJson("{\"sub\":\"jdoe\"}").withFixedDelay(2000)));

        Throwable failure = catchThrowable(() -> OidcProviderClients.users(httpClients()).loadUser(userRequest()));

        assertThat(failure).isNotNull();
        assertThat(UpstreamFailures.isTimeout(failure)).isTrue();
    }

    private OAuth2RefreshTokenGrantRequest refreshRequest() {
        return new OAuth2RefreshTokenGrantRequest(registration(),
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-1", NOW, NOW.plusSeconds(30)),
                new OAuth2RefreshToken("refresh-1", NOW));
    }

    private OidcUserRequest userRequest() {
        return new OidcUserRequest(registration(),
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-1", NOW, NOW.plusSeconds(300),
                        Set.of("openid", "profile")),
                new OidcIdToken("id-1", NOW, NOW.plusSeconds(300), Map.of("sub", "jdoe")));
    }

    private ClientRegistration registration() {
        return ClientRegistration.withRegistrationId("oidc")
                .clientId("an-mfa")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/auth/callback")
                .scope("openid", "profile")
                .authorizationUri(provider.baseUrl() + "/authorize")
                .tokenUri(provider.baseUrl() + TOKEN)
                .userInfoUri(provider.baseUrl() + USER_INFO)
                .userNameAttributeName("sub")
                .build();
    }

    // The MFA's clients, here with a short read timeout
    private static OutboundHttpClients httpClients() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("settings", HttpClientSettings.defaults().withRedirects(HttpRedirects.DONT_FOLLOW)
                .withTimeouts(Duration.ofSeconds(2), Duration.ofMillis(500)));
        return new OutboundHttpClients(beans.getBeanProvider(HttpClientSettings.class),
                beans.getBeanProvider(HttpServiceClientProperties.class), beans.getBeanProvider(SslBundles.class));
    }
}
