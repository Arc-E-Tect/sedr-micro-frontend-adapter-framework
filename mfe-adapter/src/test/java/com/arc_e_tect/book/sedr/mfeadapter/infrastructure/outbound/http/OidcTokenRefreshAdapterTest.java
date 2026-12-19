package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2RefreshTokenGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The refresh of the user token at the OIDC Provider, and what its failures mean for the MFA.
 */
@DisplayName("OidcTokenRefreshAdapter")
class OidcTokenRefreshAdapterTest {

    private static final ClientRegistration LOGIN = ClientRegistration.withRegistrationId("oidc")
            .clientId("an-mfa")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/auth/callback")
            .authorizationUri("https://idp.example.com/authorize")
            .tokenUri("https://idp.example.com/token")
            .build();
    private static final UserToken EXPIRING = new UserToken("access-1", Instant.now().plusSeconds(30), "jdoe", "refresh-1");

    @Test
    @DisplayName("refreshes with the login's registration and the session's refresh token, and keeps the subject")
    void refreshes() {
        AtomicReference<OAuth2RefreshTokenGrantRequest> sent = new AtomicReference<>();
        Instant expires = Instant.now().plusSeconds(300);

        UserToken refreshed = adapter(request -> {
            sent.set(request);
            return OAuth2AccessTokenResponse.withToken("access-2").tokenType(OAuth2AccessToken.TokenType.BEARER)
                    .expiresIn(300).refreshToken("refresh-2").build();
        }).refresh(EXPIRING);

        assertThat(sent.get().getClientRegistration()).isEqualTo(LOGIN);
        assertThat(sent.get().getAccessToken().getTokenValue()).isEqualTo("access-1");
        assertThat(sent.get().getRefreshToken().getTokenValue()).isEqualTo("refresh-1");
        assertThat(refreshed.tokenValue()).isEqualTo("access-2");
        assertThat(refreshed.refreshToken()).isEqualTo("refresh-2");
        assertThat(refreshed.subject()).isEqualTo("jdoe");
        assertThat(refreshed.expiresAt()).isBetween(expires.minusSeconds(5), expires.plusSeconds(5));
    }

    @Test
    @DisplayName("the provider no longer accepts the refresh token → the user has to log in again")
    void invalidGrant() {
        assertThatThrownBy(() -> adapter(failing(new OAuth2AuthorizationException(new OAuth2Error("invalid_grant"))))
                .refresh(EXPIRING))
                .isInstanceOf(AuthenticationException.class);
    }

    @Test
    @DisplayName("the provider doesn't answer in time → 504")
    void timeout() {
        assertThatThrownBy(() -> adapter(failing(new OAuth2AuthorizationException(new OAuth2Error("server_error"),
                new ResourceAccessException("read timed out", new SocketTimeoutException())))).refresh(EXPIRING))
                .isInstanceOf(UpstreamTimeoutException.class);
    }

    @Test
    @DisplayName("the provider can't be reached → 503")
    void unreachable() {
        assertThatThrownBy(() -> adapter(failing(new OAuth2AuthorizationException(new OAuth2Error("server_error"),
                new ResourceAccessException("refused", new ConnectException())))).refresh(EXPIRING))
                .isInstanceOf(UpstreamUnavailableException.class);
    }

    @Test
    @DisplayName("the provider answers with another error → 502")
    void otherError() {
        assertThatThrownBy(() -> adapter(failing(new OAuth2AuthorizationException(new OAuth2Error("server_error"))))
                .refresh(EXPIRING))
                .isInstanceOf(BadUpstreamResponseException.class);
    }

    private static OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> failing(OAuth2AuthorizationException e) {
        return request -> {
            throw e;
        };
    }

    private static OidcTokenRefreshAdapter adapter(OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> endpoint) {
        return new OidcTokenRefreshAdapter(new InMemoryClientRegistrationRepository(LOGIN), endpoint);
    }
}
