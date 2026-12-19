package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code GET /auth/session}: whether the user has a valid session, as a status only.
 */
@DisplayName("SessionController")
class SessionControllerTest {

    @Test
    @DisplayName("a user → 200, without a body")
    void user() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/session");
        request.setUserPrincipal(new TestingAuthenticationToken("jdoe", "N/A"));

        var response = new SessionController().session(request);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.hasBody()).isFalse();
    }

    @Test
    @DisplayName("no user → a valid session is required")
    void noUser() {
        assertThatThrownBy(() -> new SessionController().session(new MockHttpServletRequest("GET", "/auth/session")))
                .isInstanceOf(AuthenticationException.class)
                .hasMessage("A valid session is required");
    }
}
