package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.TokenRevocationPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("LogoutApplicationService")
class LogoutApplicationServiceTest {

    @Test
    @DisplayName("logout – revokes the user token")
    void logout_revokesUserToken() {
        TokenRevocationPort tokenRevocation = mock(TokenRevocationPort.class);
        UserToken userToken = new UserToken("tok-abc", Instant.now().plusSeconds(300), "user-123");

        new LogoutApplicationService(tokenRevocation).logout(userToken);

        verify(tokenRevocation).revoke(userToken);
    }

    @Test
    @DisplayName("logout – succeeds when the token can't be revoked: nothing keeps a user from logging out")
    void logout_revocationFails_succeeds() {
        TokenRevocationPort tokenRevocation = mock(TokenRevocationPort.class);
        willThrow(new UpstreamUnavailableException("OIDC provider", new ConnectException()))
                .given(tokenRevocation).revoke(any());
        UserToken userToken = new UserToken("tok-abc", Instant.now().plusSeconds(300), "user-123");

        assertThatCode(() -> new LogoutApplicationService(tokenRevocation).logout(userToken))
                .doesNotThrowAnyException();
    }
}
