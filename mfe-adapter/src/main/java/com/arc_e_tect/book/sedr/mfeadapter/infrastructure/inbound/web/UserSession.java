package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;

import java.util.List;
import java.util.Optional;

/**
 * The user's session: an {@link HttpSession}, kept by Spring Session, that holds the
 * user token and Spring Security's context.
 *
 * <p>The framework's login uses this class, and so does an MFA with a login of its own:
 * {@link #start} after the user has authenticated, {@link #end} at logout.
 */
public final class UserSession {

    private static final String USER_TOKEN = UserSession.class.getName() + ".userToken";

    private UserSession() {
    }

    /**
     * Starts a session for an authenticated user.
     * A session that the request already has is deleted, so an id that was known
     * before the login is worth nothing after it (session fixation).
     *
     * @param request   the request that completes the login
     * @param response  its response, which gets the session cookie
     * @param userToken the token of the authenticated user, kept in the session
     */
    public static void start(HttpServletRequest request, HttpServletResponse response, UserToken userToken) {
        end(request);
        request.getSession(true).setAttribute(USER_TOKEN, userToken);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new PreAuthenticatedAuthenticationToken(userToken.subject(), "N/A", List.of()));
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
    }

    /**
     * @param request the current request
     * @return the user token in the request's session; empty without a session
     */
    public static Optional<UserToken> userToken(HttpServletRequest request) {
        return Optional.ofNullable(request.getSession(false))
                .map(session -> (UserToken) session.getAttribute(USER_TOKEN));
    }

    static Optional<UserToken> userToken(Session session) {
        return Optional.ofNullable(session.getAttribute(USER_TOKEN));
    }

    static void replaceUserToken(Session session, UserToken userToken) {
        session.setAttribute(USER_TOKEN, userToken);
    }

    /**
     * Ends the request's session, which also expires its cookie.
     * Does nothing without a session.
     *
     * @param request the current request
     */
    public static void end(HttpServletRequest request) {
        Optional.ofNullable(request.getSession(false)).ifPresent(HttpSession::invalidate);
    }
}
