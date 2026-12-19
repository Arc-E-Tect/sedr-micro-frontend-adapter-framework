package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

import java.io.IOException;
import java.net.ConnectException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the running application of one replica can't show: a session that several replicas
 * of the MFA share, and a login of the MFA's own.
 */
@DisplayName("ValidUserToken")
class ValidUserTokenTest {

    private static final UserToken EXPIRED = new UserToken("expired", Instant.now().minusSeconds(1), "jdoe", "refresh-1");
    private static final UserToken REFRESHED = new UserToken("refreshed", Instant.now().plusSeconds(600), "jdoe", "refresh-3");
    private static final UserToken EXPIRING = new UserToken("expiring", Instant.now().plusSeconds(30), "jdoe", "refresh-1");
    private static final UserToken OF_OTHER_REPLICA = new UserToken("new", Instant.now().plusSeconds(600), "jdoe", "refresh-2");

    private final Map<String, org.springframework.session.Session> store = new ConcurrentHashMap<>();
    private final MapSessionRepository sessions = new MapSessionRepository(store);

    @Test
    @DisplayName("shared session: the refresh is refused because another replica was first → uses that one's token, also for the next request")
    void otherReplicaWasFirst() throws Exception {
        UserTokenRefreshPort refused = token -> {
            storedSession().setAttribute(attributeName(), OF_OTHER_REPLICA);
            throw new AuthenticationException("The refresh token was refused");
        };

        assertThat(validTokenIn(startSession(), refused)).contains(OF_OTHER_REPLICA);
        assertThat(store).hasSize(1);
        assertThat(UserSession.userToken(storedSession())).contains(OF_OTHER_REPLICA);
    }

    @Test
    @DisplayName("shared session: another replica refreshed the token just before → uses that one, without a refresh, also for the next request")
    void otherReplicaIsDone() throws Exception {
        AtomicReference<Optional<UserToken>> token = new AtomicReference<>();
        UserTokenRefreshPort never = expired -> {
            throw new AssertionError("no refresh expected");
        };

        inSession(startSession(), request -> {
            request.getSession(false);   // this replica has read the session …
            storedSession().setAttribute(attributeName(), OF_OTHER_REPLICA);   // … before the other one changed it
            token.set(new ValidUserToken(sessions, Optional.of(never)).of(request));
        });

        assertThat(token.get()).contains(OF_OTHER_REPLICA);
        assertThat(UserSession.userToken(storedSession())).contains(OF_OTHER_REPLICA);
    }

    @Test
    @DisplayName("shared session: the user logged out at another replica meanwhile → no token, and the session doesn't come back")
    void loggedOutAtOtherReplica() throws Exception {
        UserTokenRefreshPort slow = token -> {
            store.clear();
            return OF_OTHER_REPLICA;
        };
        String session = startSession();

        assertThatThrownBy(() -> validTokenIn(session, slow)).isInstanceOf(AuthenticationException.class)
                .hasMessage("A valid session is required");
        assertThat(store).isEmpty();
    }

    @Test
    @DisplayName("a login of the MFA's own, without a way to refresh → an expired token ends the session")
    void withoutRefreshPort() throws Exception {
        String session = startSession();

        assertThatThrownBy(() -> inSession(session, request -> new ValidUserToken(sessions, Optional.empty()).of(request)))
                .isInstanceOf(AuthenticationException.class)
                .hasMessage("A valid session is required");
        assertThat(store).isEmpty();
    }

    @Test
    @DisplayName("an expired token → refreshed, and the new token is in the store for the next request")
    void refreshes() throws Exception {
        String session = startSession();

        assertThat(validTokenIn(session, token -> REFRESHED)).contains(REFRESHED);
        assertThat(UserSession.userToken(storedSession())).contains(REFRESHED);
    }

    @Test
    @DisplayName("a token that is valid for long enough → used as it is, without a refresh")
    void validToken() throws Exception {
        UserToken valid = new UserToken("valid", Instant.now().plusSeconds(600), "jdoe", "refresh-1");
        UserTokenRefreshPort never = token -> {
            throw new AssertionError("no refresh expected");
        };

        assertThat(validTokenIn(startSession(valid), never)).contains(valid);
    }

    @Test
    @DisplayName("a token that is about to expire, without a way to refresh it → used until it expires")
    void expiringWithoutRefresh() throws Exception {
        String session = startSession(EXPIRING);

        AtomicReference<Optional<UserToken>> token = new AtomicReference<>();
        inSession(session, request -> token.set(new ValidUserToken(sessions, Optional.empty()).of(request)));
        assertThat(token.get()).contains(EXPIRING);
    }

    @Test
    @DisplayName("an expired token whose refresh is refused, and no other replica was first → the session ends")
    void refusedAndExpired() throws Exception {
        UserTokenRefreshPort refused = token -> {
            throw new AuthenticationException("The refresh token was refused");
        };
        String session = startSession();

        assertThatThrownBy(() -> validTokenIn(session, refused)).isInstanceOf(AuthenticationException.class)
                .hasMessage("A valid session is required");
        assertThat(store).isEmpty();
    }

    @Test
    @DisplayName("a token that is about to expire, whose refresh is refused while the session ends → used until it expires")
    void refusedWhileSessionEnds() throws Exception {
        UserTokenRefreshPort refused = token -> {
            store.clear();
            throw new AuthenticationException("The refresh token was refused");
        };

        assertThat(validTokenIn(startSession(EXPIRING), refused)).contains(EXPIRING);
    }

    @Test
    @DisplayName("the OIDC Provider fails, the token is about to expire → used until it expires, and the session is kept")
    void providerFailsBeforeExpiry() throws Exception {
        UserTokenRefreshPort failing = token -> {
            throw new UpstreamUnavailableException("OIDC provider", new ConnectException());
        };

        assertThat(validTokenIn(startSession(EXPIRING), failing)).contains(EXPIRING);
        assertThat(store).hasSize(1);
    }

    @Test
    @DisplayName("the OIDC Provider fails, the token has expired → the provider's failure, and the session is kept")
    void providerFailsAfterExpiry() throws Exception {
        UserTokenRefreshPort failing = token -> {
            throw new UpstreamUnavailableException("OIDC provider", new ConnectException());
        };
        String session = startSession();

        assertThatThrownBy(() -> validTokenIn(session, failing)).isInstanceOf(UpstreamUnavailableException.class);
        assertThat(store).hasSize(1);
    }

    @Test
    @DisplayName("a refreshed token → in the store at once, for the session's requests that run at the same time")
    void refreshedTokenInStoreAtOnce() throws Exception {
        String session = startSession();
        AtomicReference<Optional<UserToken>> inStore = new AtomicReference<>();

        inSession(session, request -> {
            new ValidUserToken(sessions, Optional.of(token -> REFRESHED)).of(request);
            inStore.set(UserSession.userToken(storedSession()));   // before this request ends
        });

        assertThat(inStore.get()).contains(REFRESHED);
    }

    @Test
    @DisplayName("a request without a session → no token")
    void withoutSession() {
        assertThat(new ValidUserToken(sessions, Optional.empty()).of(new MockHttpServletRequest())).isEmpty();
    }

    private Optional<UserToken> validTokenIn(String session, UserTokenRefreshPort refresh) throws Exception {
        AtomicReference<Optional<UserToken>> token = new AtomicReference<>();
        inSession(session, request -> token.set(new ValidUserToken(sessions, Optional.of(refresh)).of(request)));
        return token.get();
    }

    private String startSession() throws Exception {
        return startSession(EXPIRED);
    }

    private String startSession(UserToken userToken) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        perform(new MockHttpServletRequest(), response,
                request -> UserSession.start(request, response, userToken));
        return response.getCookie("SESSION").getValue();
    }

    private void inSession(String session, Handler handler) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie("SESSION", session));
        perform(request, new MockHttpServletResponse(), handler);
    }

    // As in the running application, the session comes from Spring Session's filter
    private void perform(HttpServletRequest request, HttpServletResponse response, Handler handler)
            throws ServletException, IOException {
        new SessionRepositoryFilter<>(sessions).doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                handler.handle((HttpServletRequest) req);
            }
        });
    }

    private MapSession storedSession() {
        return (MapSession) store.values().iterator().next();
    }

    private String attributeName() {
        return storedSession().getAttributeNames().stream()
                .filter(name -> storedSession().getAttribute(name) instanceof UserToken)
                .findFirst().orElseThrow();
    }

    @FunctionalInterface
    private interface Handler {
        void handle(HttpServletRequest request);
    }
}
