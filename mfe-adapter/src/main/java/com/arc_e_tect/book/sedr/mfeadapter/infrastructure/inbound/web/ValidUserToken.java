package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.MfeAdapterException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.session.SessionRepository;

import java.time.Duration;
import java.util.Optional;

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
 * For the same reason a new token goes straight to the store.
 */
public class ValidUserToken {

    private static final Logger log = LoggerFactory.getLogger(ValidUserToken.class);

    /** A token that expires within this time is refreshed, so it doesn't expire on its way. */
    private static final Duration MARGIN = Duration.ofMinutes(1);

    private final SessionStore<?> store;
    private final Optional<UserTokenRefreshPort> refresh;

    /**
     * @param sessions the store of the sessions
     * @param refresh  gets a new token; empty when a login of the MFA's own has no way to
     */
    public ValidUserToken(SessionRepository<?> sessions, Optional<UserTokenRefreshPort> refresh) {
        this.store = new SessionStore<>(sessions);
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
        UserToken token = store.oneByOne(sessionId, () -> stored(sessionId)
                .flatMap(stored -> stored.expiresWithin(MARGIN) ? refreshed(request, sessionId, stored) : Optional.of(stored))
                .orElseThrow(() -> sessionEnded(request)));
        // The request's copy of the session is saved when the request ends
        UserSession.keepUserToken(request, token);
        return token;
    }

    // Empty when the user has to log in again
    private Optional<UserToken> refreshed(HttpServletRequest request, String sessionId, UserToken current) {
        Optional<UserToken> unlessExpired = Optional.of(current).filter(token -> !token.isExpired());
        if (refresh.isEmpty() || current.refreshToken() == null) {
            return unlessExpired;
        }
        try {
            UserToken token = refresh.get().refresh(current);
            log.debug("User token refreshed for subject '{}'", token.subject());
            return store.change(request, session -> UserSession.replaceUserToken(session, token))
                    ? Optional.of(token) : Optional.empty();
        } catch (AuthenticationException e) {
            log.debug("The refresh token of subject '{}' was refused", current.subject(), e);
            return stored(sessionId).filter(token -> !token.isExpired()).or(() -> unlessExpired);
        } catch (MfeAdapterException e) {
            log.warn("The user token of subject '{}' could not be refreshed", current.subject(), e);
            return Optional.of(unlessExpired.orElseThrow(() -> e));
        }
    }

    private Optional<UserToken> stored(String sessionId) {
        return store.find(sessionId).flatMap(UserSession::userToken);
    }

    private static AuthenticationException sessionEnded(HttpServletRequest request) {
        UserSession.end(request);
        return new AuthenticationException("A valid session is required");
    }
}
