package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.MfeAdapterException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.LoginClientRegistrations;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.UserTokens;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2RefreshTokenGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.web.client.ResourceAccessException;

/**
 * Refreshes a user token (RFC 6749, section 6) at the OIDC Provider, with Spring
 * Security's OAuth 2.0 client, as the client that the user logged in with.
 *
 * <p>When the provider can't be reached, the adapter raises an
 * {@link UpstreamUnavailableException}, and when it answers with anything but a token or
 * the refusal of the refresh token, a {@link BadUpstreamResponseException}.
 */
public class OidcTokenRefreshAdapter implements UserTokenRefreshPort {

    private static final String OIDC_PROVIDER = "OIDC provider";

    private final ClientRegistrationRepository clientRegistrations;
    private final OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> tokenEndpoint;

    /**
     * @param clientRegistrations the login's registration
     * @param tokenEndpoint       Spring Security's client for the provider's token endpoint
     */
    public OidcTokenRefreshAdapter(ClientRegistrationRepository clientRegistrations,
                                   OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> tokenEndpoint) {
        this.clientRegistrations = clientRegistrations;
        this.tokenEndpoint = tokenEndpoint;
    }

    @Override
    public UserToken refresh(UserToken userToken) {
        OAuth2RefreshTokenGrantRequest request = new OAuth2RefreshTokenGrantRequest(
                LoginClientRegistrations.only(clientRegistrations),
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, userToken.tokenValue(), null, null),
                new OAuth2RefreshToken(userToken.refreshToken(), null));
        try {
            // Holds the current refresh token when the provider doesn't replace it
            OAuth2AccessTokenResponse response = tokenEndpoint.getTokenResponse(request);
            return UserTokens.of(response.getAccessToken(), response.getRefreshToken(), userToken.subject());
        } catch (OAuth2AuthorizationException e) {
            throw failure(e);
        }
    }

    private static MfeAdapterException failure(OAuth2AuthorizationException e) {
        if (OAuth2ErrorCodes.INVALID_GRANT.equals(e.getError().getErrorCode())) {
            return new AuthenticationException("The OIDC provider no longer accepts the refresh token", e);
        }
        if (UpstreamFailures.isTimeout(e)) {
            return new UpstreamTimeoutException(OIDC_PROVIDER, e);
        }
        return e.getCause() instanceof ResourceAccessException
                ? new UpstreamUnavailableException(OIDC_PROVIDER, e)
                : new BadUpstreamResponseException(OIDC_PROVIDER, e);
    }
}
