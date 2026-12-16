package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthenticationController")
class AuthenticationControllerTest {

    private static final UserToken USER_TOKEN =
            new UserToken("tok", Instant.now().plusSeconds(300), "user-123");

    @Mock
    private AuthenticateUserUseCase authenticateUserUseCase;

    @Mock
    private IdentityProviderPort identityProvider;

    private AuthenticationController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthenticationController(authenticateUserUseCase, identityProvider);
    }

    private MockHttpServletRequest buildRequest(String scheme, String serverName, int port, String path) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme(scheme);
        req.setServerName(serverName);
        req.setServerPort(port);
        req.setRequestURI(path);
        return req;
    }

    // -----------------------------------------------------------------
    // GET /auth/login
    // -----------------------------------------------------------------

    @Test
    @DisplayName("login – redirects to OIDC provider authorization URL")
    void login_redirectsToOidcProvider() {
        when(identityProvider.buildAuthorizationUrl(anyString(), anyString()))
                .thenReturn("http://idp/auth?response_type=code&state=abc");

        MockHttpServletRequest req = buildRequest("http", "localhost", 8080, "/auth/login");
        ResponseEntity<Void> response = controller.login("/", req);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).hasToString("http://idp/auth?response_type=code&state=abc");
    }

    @Test
    @DisplayName("login – passes callback URI built from request to identity provider")
    void login_passesCallbackUriToIdp() {
        when(identityProvider.buildAuthorizationUrl(anyString(), anyString()))
                .thenReturn("http://idp/auth");

        MockHttpServletRequest req = buildRequest("https", "myapp.example.com", 443, "/auth/login");
        controller.login("/dashboard", req);

        verify(identityProvider).buildAuthorizationUrl(
                org.mockito.ArgumentMatchers.contains("/auth/callback"),
                anyString()
        );
    }

    // -----------------------------------------------------------------
    // GET /auth/callback
    // -----------------------------------------------------------------

    @Test
    @DisplayName("callback – exchanges the code, starts the user's session and redirects to /")
    void callback_startsSessionAndRedirects() {
        when(authenticateUserUseCase.authenticate(anyString(), anyString())).thenReturn(USER_TOKEN);
        MockHttpServletRequest req = buildRequest("http", "localhost", 8080, "/auth/callback");

        ResponseEntity<Void> response =
                controller.callback("auth-code", "state123", req, new MockHttpServletResponse());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).hasToString("/");
        assertThat(UserSession.userToken(req)).contains(USER_TOKEN);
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
        verify(authenticateUserUseCase).logout(USER_TOKEN);
        assertThat(req.getSession(false)).isNull();
    }

    @Test
    @DisplayName("logout – without a session: nothing to revoke, and no session is started")
    void logout_withoutSession_doesNothing() {
        MockHttpServletRequest req = new MockHttpServletRequest();

        ResponseEntity<Void> response = controller.logout(req);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(authenticateUserUseCase, never()).logout(any());
        assertThat(req.getSession(false)).isNull();
    }
}
