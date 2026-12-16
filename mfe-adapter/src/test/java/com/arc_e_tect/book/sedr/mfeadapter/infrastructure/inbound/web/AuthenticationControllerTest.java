package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthenticationController")
class AuthenticationControllerTest {

    private static final UserToken USER_TOKEN =
            new UserToken("tok", Instant.now().plusSeconds(300), "user-123");

    @Mock
    private LogoutUserUseCase logoutUserUseCase;

    private AuthenticationController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthenticationController(logoutUserUseCase);
    }

    // -----------------------------------------------------------------
    // POST /auth/logout
    // -----------------------------------------------------------------

    @Test
    @DisplayName("logout – revokes the session's user token and ends the session")
    void logout_revokesTokenAndEndsSession() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        UserSession.start(req, new MockHttpServletResponse(), USER_TOKEN);

        ResponseEntity<Void> response = controller.logout(req);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(logoutUserUseCase).logout(USER_TOKEN);
        assertThat(req.getSession(false)).isNull();
    }

    @Test
    @DisplayName("logout – without a session: nothing to revoke, and no session is started")
    void logout_withoutSession_doesNothing() {
        MockHttpServletRequest req = new MockHttpServletRequest();

        ResponseEntity<Void> response = controller.logout(req);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(logoutUserUseCase, never()).logout(any());
        assertThat(req.getSession(false)).isNull();
    }
}
