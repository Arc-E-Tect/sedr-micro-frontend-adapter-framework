package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The user token from an answer of the OIDC Provider.
 */
@DisplayName("UserTokens")
class UserTokensTest {

    private static final Instant NOW = Instant.now();

    @Test
    @DisplayName("the access token, when it expires, the subject and the refresh token")
    void userToken() {
        UserToken token = UserTokens.of(access(300), new OAuth2RefreshToken("refresh-1", NOW), "jdoe");

        assertThat(token).isEqualTo(new UserToken("access-1", NOW.plusSeconds(300), "jdoe", "refresh-1"));
    }

    @Test
    @DisplayName("without a refresh token: none")
    void withoutRefreshToken() {
        assertThat(UserTokens.of(access(300), null, "jdoe").refreshToken()).isNull();
    }

    @Test
    @DisplayName("an answer without expires_in, for which Spring Security makes the token live one second: no expiry")
    void unknownExpiry() {
        assertThat(UserTokens.expiry(access(1))).isNull();
        assertThat(UserTokens.expiry(access(2))).isEqualTo(NOW.plusSeconds(2));
    }

    private static OAuth2AccessToken access(int lifetimeSeconds) {
        return new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-1", NOW, NOW.plusSeconds(lifetimeSeconds));
    }
}
