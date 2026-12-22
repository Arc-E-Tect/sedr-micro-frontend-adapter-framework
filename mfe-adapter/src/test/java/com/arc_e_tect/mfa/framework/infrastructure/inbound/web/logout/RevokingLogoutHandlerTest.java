package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.net.ConnectException;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The part of the logout that revokes the user's tokens: before Spring Security ends the session,
 * and never in the way of the logout.
 */
@DisplayName("RevokingLogoutHandler")
@ExtendWith(OutputCaptureExtension.class)
class RevokingLogoutHandlerTest {

    private static final UserToken USER_TOKEN = new UserToken("tok", Instant.now().plusSeconds(300), "user-123");

    private final LogoutUserUseCase logoutUserUseCase = mock(LogoutUserUseCase.class);
    private final RevokingLogoutHandler handler = new RevokingLogoutHandler(logoutUserUseCase);

    @Test
    @DisplayName("logs out the session's user, and leaves ending the session to Spring Security")
    void logsOutTheSessionsUser() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        UserSession.start(request, new MockHttpServletResponse(), USER_TOKEN);

        handler.logout(request, new MockHttpServletResponse(), null);

        verify(logoutUserUseCase).logout(USER_TOKEN);
        assertThat(request.getSession(false)).isNotNull();
    }

    @Test
    @DisplayName("without a session: nothing to log out, and no session is started")
    void withoutSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        handler.logout(request, new MockHttpServletResponse(), null);

        verify(logoutUserUseCase, never()).logout(any());
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    @DisplayName("a use case that fails, such as one of the MFA's own, doesn't stop the logout, and is logged")
    void failingUseCase(CapturedOutput output) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        UserSession.start(request, new MockHttpServletResponse(), USER_TOKEN);
        willThrow(new UpstreamUnavailableException("OIDC provider", new ConnectException("refused")))
                .given(logoutUserUseCase).logout(any());

        handler.logout(request, new MockHttpServletResponse(), null);

        assertThat(output).contains("user-123").contains("The OIDC provider is unavailable");
    }
}
