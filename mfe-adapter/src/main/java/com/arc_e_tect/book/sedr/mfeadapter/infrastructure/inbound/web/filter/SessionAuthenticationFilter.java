package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.Session;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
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

/**
 * Security filter that turns a valid MFA session into a Spring Security
 * {@link org.springframework.security.core.Authentication}.
 *
 * <p>The filter reads the session cookie, asks the {@link AuthenticateUserUseCase}
 * for the valid session it names, and, when there is one, stores a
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

    private final AuthenticateUserUseCase authenticateUserUseCase;
    private final String cookieName;
    private final SecurityContextHolderStrategy securityContextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    /**
     * @param authenticateUserUseCase use case that resolves a session id to a valid session
     * @param cookieName              name of the MFA session cookie
     */
    public SessionAuthenticationFilter(AuthenticateUserUseCase authenticateUserUseCase, String cookieName) {
        this.authenticateUserUseCase = authenticateUserUseCase;
        this.cookieName = cookieName;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String sessionId = extractSessionId(request);
        if (sessionId != null) {
            try {
                Session session = authenticateUserUseCase.getValidSession(sessionId);
                SecurityContext context = securityContextHolderStrategy.createEmptyContext();
                context.setAuthentication(new PreAuthenticatedAuthenticationToken(
                        session.subject(), session.sessionId(), List.of()));
                securityContextHolderStrategy.setContext(context);
            } catch (AuthenticationException e) {
                log.debug("No valid session for the session cookie: {}", e.getMessage());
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
