package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The inner token in the session: exchanged once, shared by the session's requests, and exchanged
 * again when it is about to expire.
 */
@DisplayName("SessionInnerToken")
class SessionInnerTokenTest {

    private static final UserToken USER_TOKEN = new UserToken("user-1", Instant.now().plusSeconds(600), "jdoe");
    private static final InnerToken VALID = innerToken("inner-1", 600);
    private static final InnerToken EXPIRING = innerToken("inner-expiring", 30);
    private static final InnerToken NEW = innerToken("inner-2", 600);

    private final Map<String, Session> store = new ConcurrentHashMap<>();
    private final MapSessionRepository sessions = new MapSessionRepository(store);
    private final AtomicInteger exchanges = new AtomicInteger();

    @Test
    @DisplayName("the first request of a session → exchanged, and kept in the store for the next requests")
    void firstRequest() throws Exception {
        String session = startSession();

        assertThat(innerTokenIn(session, exchangeFor(NEW))).isEqualTo(NEW);
        assertThat(innerTokenIn(session, exchangeFor(VALID))).isEqualTo(NEW);
        assertThat(exchanges).hasValue(1);
    }

    @Test
    @DisplayName("a token that is about to expire → exchanged again")
    void expiring() throws Exception {
        String session = startSession();
        innerTokenIn(session, exchangeFor(EXPIRING));

        assertThat(innerTokenIn(session, exchangeFor(NEW))).isEqualTo(NEW);
        assertThat(innerTokenIn(session, exchangeFor(VALID))).isEqualTo(NEW);
        assertThat(exchanges).hasValue(2);
    }

    @Test
    @DisplayName("another request exchanged it after this one read its session → that one's token, without an exchange, also for the next request")
    void otherRequestWasFirst() throws Exception {
        String session = startSession();
        AtomicReference<InnerToken> token = new AtomicReference<>();

        inSession(session, request -> {
            request.getSession(false);   // this request has read the session …
            UserSession.replaceInnerToken(storedSession(), VALID);   // … before another one stored a token
            token.set(new SessionInnerToken(sessions, request).of(USER_TOKEN, exchangeFor(NEW)));
        });

        assertThat(token.get()).isEqualTo(VALID);
        assertThat(exchanges).hasValue(0);
        assertThat(UserSession.innerToken(storedSession())).contains(VALID);
    }

    @Test
    @DisplayName("the session ends during the exchange → the token, and the session doesn't come back")
    void sessionEnds() throws Exception {
        String session = startSession();
        InnerTokenServicePort exchangeWhileLoggingOut = userToken -> {
            store.clear();
            return NEW;
        };

        assertThat(innerTokenIn(session, exchangeWhileLoggingOut)).isEqualTo(NEW);
        assertThat(store).isEmpty();
    }

    @Test
    @DisplayName("an exchanged token → in the store at once, for the session's requests that run at the same time")
    void exchangedTokenInStoreAtOnce() throws Exception {
        String session = startSession();
        AtomicReference<Optional<InnerToken>> inStore = new AtomicReference<>();

        inSession(session, request -> {
            new SessionInnerToken(sessions, request).of(USER_TOKEN, exchangeFor(NEW));
            inStore.set(UserSession.innerToken(storedSession()));   // before this request ends
        });

        assertThat(inStore.get()).contains(NEW);
    }

    @Test
    @DisplayName("a valid token in the request's session → used, without a look in the store")
    void validTokenInSession() throws Exception {
        String session = startSession();
        innerTokenIn(session, exchangeFor(VALID));
        AtomicInteger lookups = new AtomicInteger();
        SessionRepository<MapSession> counted = new SessionRepository<>() {
            @Override
            public MapSession createSession() {
                return sessions.createSession();
            }

            @Override
            public void save(MapSession session) {
                sessions.save(session);
            }

            @Override
            public MapSession findById(String id) {
                lookups.incrementAndGet();
                return sessions.findById(id);
            }

            @Override
            public void deleteById(String id) {
                sessions.deleteById(id);
            }
        };
        AtomicReference<InnerToken> token = new AtomicReference<>();

        inSession(session, request -> token.set(new SessionInnerToken(counted, request).of(USER_TOKEN, exchangeFor(NEW))));

        assertThat(token.get()).isEqualTo(VALID);
        assertThat(lookups).hasValue(0);
    }

    private InnerTokenServicePort exchangeFor(InnerToken token) {
        return userToken -> {
            assertThat(userToken).isEqualTo(USER_TOKEN);
            exchanges.incrementAndGet();
            return token;
        };
    }

    private static InnerToken innerToken(String value, int validForSeconds) {
        return new InnerToken(value, Map.of("sub", "jdoe"), Instant.now().plusSeconds(validForSeconds));
    }

    private InnerToken innerTokenIn(String session, InnerTokenServicePort exchange) throws Exception {
        AtomicReference<InnerToken> token = new AtomicReference<>();
        inSession(session, request -> token.set(new SessionInnerToken(sessions, request).of(USER_TOKEN, exchange)));
        return token.get();
    }

    private String startSession() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        perform(new MockHttpServletRequest(), response, request -> UserSession.start(request, response, USER_TOKEN));
        return response.getCookie("SESSION").getValue();
    }

    private void inSession(String session, Handler handler) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("SESSION", session));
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

    @FunctionalInterface
    private interface Handler {
        void handle(HttpServletRequest request);
    }
}
