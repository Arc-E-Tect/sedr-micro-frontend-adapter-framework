package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

/**
 * Ends a session at its maximum lifetime, however active the user is.
 *
 * <p>Spring Session ends a session that is idle for too long, but a stolen session
 * that is kept busy would otherwise live forever.
 * The filter runs before Spring Security reads the session, so a request with a
 * session past its maximum lifetime is handled as one without a session.
 *
 * <p>The filter is created by the security configuration and runs only inside
 * the security filter chain, so it is not a Spring bean.
 */
public class SessionLifetimeFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SessionLifetimeFilter.class);

    private final Duration maxLifetime;

    /**
     * @param maxLifetime how long after its start a session ends at the latest
     */
    public SessionLifetimeFilter(Duration maxLifetime) {
        this.maxLifetime = maxLifetime;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        HttpSession session = request.getSession(false);
        if (session != null && hasReachedMaxLifetime(session)) {
            log.debug("Session ended at its maximum lifetime of {}", maxLifetime);
            session.invalidate();
        }
        filterChain.doFilter(request, response);
    }

    private boolean hasReachedMaxLifetime(HttpSession session) {
        return !Instant.now().isBefore(Instant.ofEpochMilli(session.getCreationTime()).plus(maxLifetime));
    }
}
