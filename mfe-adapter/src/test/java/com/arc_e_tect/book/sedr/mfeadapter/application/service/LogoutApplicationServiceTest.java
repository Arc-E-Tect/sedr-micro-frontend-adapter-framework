package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.TokenRevocationPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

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
}
