package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.Session;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.SessionStorePort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Security filter that turns a valid MFA session into a Spring Security
 * {@link org.springframework.security.core.Authentication}.
 *
 * <p>The filter reads the session cookie, looks up the session it names in the
 * {@link SessionStorePort}, and, when it exists and has not expired, when there is one, stores a
 * {@link PreAuthenticatedAuthenticationToken} with the session's subject as
 * principal and its id as credentials in the security context.
 * A request without a cookie, or with an unknown or expired session, stays
 * unauthenticated; the authorization rules in
 * {@link com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.SecurityConfiguration}
 * decide whether that is allowed.
 *
 * <p>The filter is created by the security configuration and runs only inside
 * the security filter chain, so it is not a Spring bean.
 */
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SessionAuthenticationFilter.class);

    private final SessionStorePort sessionStore;
    private final String cookieName;
    private final SecurityContextHolderStrategy securityContextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    /**
     * @param authenticateUserUseCase use case that resolves a session id to a valid session
     * @param cookieName              name of the MFA session cookie
     */
    public SessionAuthenticationFilter(SessionStorePort sessionStore, String cookieName) {
        this.sessionStore = sessionStore;
        this.cookieName = cookieName;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String sessionId = extractSessionId(request);
        if (sessionId != null) {
            Optional<Session> session = sessionStore.findById(sessionId).filter(s -> !s.isExpired());
            if (session.isPresent()) {
                SecurityContext context = securityContextHolderStrategy.createEmptyContext();
                context.setAuthentication(new PreAuthenticatedAuthenticationToken(
                        session.get().subject(), session.get().sessionId(), List.of()));
                securityContextHolderStrategy.setContext(context);
            } else {
                log.debug("No valid session for the session cookie");
            }
        }

        filterChain.doFilter(request, response);
    }

    private String extractSessionId(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(c -> cookieName.equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
