package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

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

    /** Changes the session; returns {@code false} when it has ended meanwhile. */
    boolean change(String sessionId, Consumer<Session> change) {
        S session = sessions.findById(sessionId);
        if (session == null) {
            return false;
        }
        change.accept(session);
        sessions.save(session);
        return true;
    }
}
