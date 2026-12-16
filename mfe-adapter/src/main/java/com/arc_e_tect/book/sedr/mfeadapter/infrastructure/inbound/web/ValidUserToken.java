package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.MfeAdapterException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import java.time.Duration;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The user token in the request's session, refreshed when it has expired or is about to,
 * so no expired token leaves the MFA.
 *
 * <p>A token that can't be refreshed is used until it expires; then the session ends and
 * the user has to log in again. While the OIDC Provider fails, the session is kept.
 *
 * <p>A provider may accept a refresh token only once. Requests of one session that arrive
 * together therefore wait for one refresh, and a refresh that is refused looks in the
 * session store whether another replica of the MFA was first.
 * For the same reason a new token goes straight to the store, instead of through the
 * request's own copy of the session, which is saved only when the request ends.
 */
public class ValidUserToken {

    private static final Logger log = LoggerFactory.getLogger(ValidUserToken.class);

    /** A token that expires within this time is refreshed, so it doesn't expire on its way. */
    private static final Duration MARGIN = Duration.ofMinutes(1);

    /** Requests of one session share a lock; sessions seldom do. */
    private static final int LOCKS = 256;

    private final StoredTokens<?> storedTokens;
    private final Optional<UserTokenRefreshPort> refresh;
    private final Object[] locks = Stream.generate(Object::new).limit(LOCKS).toArray();

    /**
     * @param sessions the store of the sessions
     * @param refresh  gets a new token; empty when a login of the MFA's own has no way to
     */
    public ValidUserToken(SessionRepository<?> sessions, Optional<UserTokenRefreshPort> refresh) {
        this.storedTokens = new StoredTokens<>(sessions);
        this.refresh = refresh;
    }

    /**
     * @param request the current request
     * @return the user token; empty without a session
     * @throws AuthenticationException when the token has expired and can't be refreshed;
     *                                 the session has then ended
     */
    public Optional<UserToken> of(HttpServletRequest request) {
        return UserSession.userToken(request)
                .map(token -> token.expiresWithin(MARGIN) ? renewed(request) : token);
    }

    private UserToken renewed(HttpServletRequest request) {
        String sessionId = request.getSession(false).getId();
        synchronized (locks[Math.floorMod(sessionId.hashCode(), LOCKS)]) {
            // The request's own copy of the session can be older than the store
            return storedTokens.find(sessionId)
                    .flatMap(token -> token.expiresWithin(MARGIN) ? refreshed(sessionId, token) : Optional.of(token))
                    .orElseThrow(() -> sessionEnded(request));
        }
    }

    // Empty when the user has to log in again
    private Optional<UserToken> refreshed(String sessionId, UserToken current) {
        Optional<UserToken> unlessExpired = Optional.of(current).filter(token -> !token.isExpired());
        if (refresh.isEmpty() || current.refreshToken() == null) {
            return unlessExpired;
        }
        try {
            UserToken token = refresh.get().refresh(current);
            log.debug("User token refreshed for subject '{}'", token.subject());
            return storedTokens.replace(sessionId, token);
        } catch (AuthenticationException e) {
            log.debug("The refresh token of subject '{}' was refused", current.subject(), e);
            return storedTokens.find(sessionId).filter(token -> !token.isExpired()).or(() -> unlessExpired);
        } catch (MfeAdapterException e) {
            log.warn("The user token of subject '{}' could not be refreshed", current.subject(), e);
            return Optional.of(unlessExpired.orElseThrow(() -> e));
        }
    }

    private static AuthenticationException sessionEnded(HttpServletRequest request) {
        UserSession.end(request);
        return new AuthenticationException("A valid session is required");
    }

    // The type parameter ties the session that is saved to the store it came from
    private record StoredTokens<S extends Session>(SessionRepository<S> sessions) {

        Optional<UserToken> find(String sessionId) {
            return Optional.ofNullable(sessions.findById(sessionId)).flatMap(UserSession::userToken);
        }

        // Empty when the session has ended meanwhile
        Optional<UserToken> replace(String sessionId, UserToken token) {
            return Optional.ofNullable(sessions.findById(sessionId)).map(session -> {
                UserSession.replaceUserToken(session, token);
                sessions.save(session);
                return token;
            });
        }
    }
}
