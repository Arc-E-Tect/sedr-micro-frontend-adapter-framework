package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;

import java.time.Duration;
import java.time.Instant;

/**
 * The framework's user token, from the tokens of Spring Security's OAuth 2.0 client.
 */
public final class UserTokens {

    // Spring Security's stand-in when the provider's answer has no expires_in, which is optional
    private static final Duration UNKNOWN_LIFETIME = Duration.ofSeconds(1);

    private UserTokens() {
    }

    /**
     * @param accessToken  the access token
     * @param refreshToken the refresh token, or {@code null}
     * @param subject      the user
     * @return the user token
     */
    public static UserToken of(OAuth2AccessToken accessToken, OAuth2RefreshToken refreshToken, String subject) {
        return new UserToken(accessToken.getTokenValue(), expiry(accessToken), subject,
                refreshToken == null ? null : refreshToken.getTokenValue());
    }

    /**
     * @param token an access token from an answer of the provider
     * @return when it expires; {@code null} when the provider didn't say
     */
    public static Instant expiry(OAuth2AccessToken token) {
        Duration lifetime = Duration.between(token.getIssuedAt(), token.getExpiresAt());
        return lifetime.equals(UNKNOWN_LIFETIME) ? null : token.getExpiresAt();
    }
}
