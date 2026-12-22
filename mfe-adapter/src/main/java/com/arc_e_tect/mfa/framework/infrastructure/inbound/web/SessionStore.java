package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The sessions as they are in the store, for tokens that the requests of one session share.
 *
 * <p>A request has a copy of its session, which can be older than the store, and which is
 * saved only when the request ends. What other requests must see goes through this class.
 * The token that a request ends up with goes to its copy as well (see {@link UserSession}): a store
 * that saves the whole session, such as Spring Session's {@code MapSessionRepository}, would otherwise
 * put the copy's older token back when the request ends.
 *
 * @param <S> ties the session that is saved to the store it came from
 */
final class SessionStore<S extends Session> {

    /** Requests of one session share a lock; sessions seldom do. */
    private static final int LOCKS = 256;

    private final SessionRepository<S> sessions;
    private final Object[] locks = Stream.generate(Object::new).limit(LOCKS).toArray();

    SessionStore(SessionRepository<S> sessions) {
        this.sessions = sessions;
    }

    /** Lets the requests of one session that arrive together at this replica wait for each other. */
    <T> T oneByOne(String sessionId, Supplier<T> action) {
        synchronized (locks[Math.floorMod(sessionId.hashCode(), LOCKS)]) {
            return action.get();
        }
    }

    Optional<Session> find(String sessionId) {
        return Optional.ofNullable(sessions.findById(sessionId));
    }

    /**
     * Changes the request's session in the store.
     *
     * @param request the request, which has a session
     * @param change  the change
     * @return {@code false} when the session has ended meanwhile; the request's copy has then ended too
     */
    boolean change(HttpServletRequest request, Consumer<Session> change) {
        S session = sessions.findById(request.getSession(false).getId());
        if (session == null) {
            // So that the copy doesn't bring the session back when the request ends
            UserSession.end(request);
            return false;
        }
        change.accept(session);
        sessions.save(session);
        return true;
    }
}
