package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.session.SessionRepository;

import java.time.Duration;
import java.util.Optional;

/**
 * The inner token in the request's session, exchanged again when it has expired or is
 * about to.
 *
 * <p>Requests of one session that arrive together wait for one exchange.
 * Two replicas of the MFA may each make one; the session keeps the last token, and both work.
 */
public class SessionInnerToken {

    /** A token that expires within this time is replaced, so it doesn't expire on its way. */
    private static final Duration MARGIN = Duration.ofMinutes(1);

    private final SessionStore<?> store;
    private final HttpServletRequest currentRequest;

    /**
     * @param sessions       the store of the sessions
     * @param currentRequest the request that the current thread handles, as Spring injects it
     */
    public SessionInnerToken(SessionRepository<?> sessions, HttpServletRequest currentRequest) {
        this.store = new SessionStore<>(sessions);
        this.currentRequest = currentRequest;
    }

    /**
     * @param userToken the valid user token of the current request's session
     * @param exchange  gets an inner token for it
     * @return the inner token
     */
    public InnerToken of(UserToken userToken, InnerTokenServicePort exchange) {
        return reusable(UserSession.innerToken(currentRequest))
                .orElseGet(() -> renewed(currentRequest.getSession(false).getId(), userToken, exchange));
    }

    private InnerToken renewed(String sessionId, UserToken userToken, InnerTokenServicePort exchange) {
        InnerToken renewed = store.oneByOne(sessionId, () ->
                // Another request may have been first
                reusable(store.find(sessionId).flatMap(UserSession::innerToken)).orElseGet(() -> {
                    InnerToken token = exchange.swapForInnerToken(userToken);
                    store.change(currentRequest, session -> UserSession.replaceInnerToken(session, token));
                    return token;
                }));
        // The request's copy of the session is saved when the request ends
        UserSession.keepInnerToken(currentRequest, renewed);
        return renewed;
    }

    private static Optional<InnerToken> reusable(Optional<InnerToken> token) {
        return token.filter(innerToken -> !innerToken.expiresWithin(MARGIN));
    }
}
