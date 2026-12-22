package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.oidc.authentication.logout.OidcLogoutToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;

import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The end of the MFA's sessions that a logout token of the identity provider names (OpenID Connect
 * Back-Channel Logout 1.0), straight in Spring Session's store.
 */
@DisplayName("BackChannelSessionLogoutHandler")
class BackChannelSessionLogoutHandlerTest {

    private static final Instant NOW = Instant.now();

    @SuppressWarnings("unchecked")
    private final FindByIndexNameSessionRepository<MapSession> sessions = mock(FindByIndexNameSessionRepository.class);
    private final BackChannelSessionLogoutHandler handler = new BackChannelSessionLogoutHandler(sessions);
    private final Map<String, MapSession> ofJdoe = new LinkedHashMap<>();
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        response = new MockHttpServletResponse();
        ofJdoe.put("session-a", session("session-a", "provider-session-a"));
        ofJdoe.put("session-b", session("session-b", "provider-session-b"));
        given(sessions.findByPrincipalName("jdoe")).willReturn(ofJdoe);
    }

    @Test
    @DisplayName("a token with a subject and a sid ends the subject's session with that sid, and no other")
    void subjectAndSid() {
        handler.logout(new MockHttpServletRequest(), response, logoutToken("jdoe", "provider-session-b"));

        verify(sessions).deleteById("session-b");
        verify(sessions, never()).deleteById("session-a");
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("a token with a subject but no sid ends every session of the subject")
    void subjectOnly() {
        handler.logout(new MockHttpServletRequest(), response, logoutToken("jdoe", null));

        verify(sessions).deleteById("session-a");
        verify(sessions).deleteById("session-b");
    }

    @Test
    @DisplayName("a session without an OIDC user, such as one started before the MFA kept it, ends only by the subject")
    void sessionWithoutOidcUser() {
        MapSession older = new MapSession("session-c");
        older.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                new PreAuthenticatedAuthenticationToken("jdoe", "N/A", List.of())));
        ofJdoe.put("session-c", older);

        handler.logout(new MockHttpServletRequest(), response, logoutToken("jdoe", "provider-session-a"));
        verify(sessions, never()).deleteById("session-c");

        handler.logout(new MockHttpServletRequest(), response, logoutToken("jdoe", null));
        verify(sessions).deleteById("session-c");
    }

    @Test
    @DisplayName("a token with a sid but no subject is refused with 400: the store finds sessions by their subject")
    void sidOnly() {
        handler.logout(new MockHttpServletRequest(), response, logoutToken(null, "provider-session-a"));

        verify(sessions, never()).findByPrincipalName(anyString());
        verify(sessions, never()).deleteById(anyString());
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsByteArray()).asString().contains("\"error\":\"invalid_request\"");
    }

    @Test
    @DisplayName("a refusal that can't be written fails the request")
    void refusalNotWritten() {
        MockHttpServletResponse broken = new MockHttpServletResponse() {
            @Override
            public PrintWriter getWriter() throws UnsupportedEncodingException {
                throw new UnsupportedEncodingException("no writer");
            }
        };

        assertThatThrownBy(() -> handler.logout(new MockHttpServletRequest(), broken, logoutToken(null, "provider-session-a")))
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("no writer");
    }

    @Test
    @DisplayName("a subject without sessions: nothing to end")
    void noSessions() {
        given(sessions.findByPrincipalName("someone-else")).willReturn(Map.of());

        handler.logout(new MockHttpServletRequest(), response, logoutToken("someone-else", null));

        verify(sessions, never()).deleteById(anyString());
        assertThat(response.getStatus()).isEqualTo(200);
    }

    private static MapSession session(String id, String providerSession) {
        OidcIdToken idToken = new OidcIdToken("id-" + id, NOW, NOW.plusSeconds(300),
                Map.of("sub", "jdoe", "sid", providerSession));
        MapSession session = new MapSession(id);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(), idToken), List.of(), "oidc")));
        return session;
    }

    // Spring Security hands the handler the validated token as the authentication's principal
    private static TestingAuthenticationToken logoutToken(String subject, String sid) {
        OidcLogoutToken.Builder token = OidcLogoutToken.withTokenValue("logout-token")
                .issuer("https://idp.example.com")
                .audience(List.of("mfa"))
                .issuedAt(NOW)
                .jti("jti-1")
                .events(Map.of("http://schemas.openid.net/event/backchannel-logout", Map.of()));
        if (subject != null) {
            token.subject(subject);
        }
        if (sid != null) {
            token.sessionId(sid);
        }
        return new TestingAuthenticationToken(token.build(), null);
    }
}
