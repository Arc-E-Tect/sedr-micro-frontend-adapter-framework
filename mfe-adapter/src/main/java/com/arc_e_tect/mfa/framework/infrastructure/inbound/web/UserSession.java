package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;

import java.util.List;
import java.util.Optional;

/**
 * The user's session: an {@link HttpSession}, kept by Spring Session, that holds the
 * user token, the inner token and Spring Security's context.
 *
 * <p>The framework's login uses this class, and so does an MFA with a login of its own:
 * {@link #start} after the user has authenticated, {@link #end} at logout.
 * The framework's logout ends it through Spring Security, which invalidates the session.
 */
public final class UserSession {

    private static final String USER_TOKEN = UserSession.class.getName() + ".userToken";
    private static final String INNER_TOKEN = UserSession.class.getName() + ".innerToken";
    private static final String NO_TOKEN_YET = "";

    private UserSession() {
    }

    /**
     * Starts a session for an authenticated user, whom Spring Security knows by the token's subject.
     * A session that the request already has is deleted, so an id that was known
     * before the login is worth nothing after it (session fixation).
     *
     * @param request   the request that completes the login
     * @param response  its response, which gets the session cookie
     * @param userToken the token of the authenticated user, kept in the session
     */
    public static void start(HttpServletRequest request, HttpServletResponse response, UserToken userToken) {
        start(request, response, userToken,
                new PreAuthenticatedAuthenticationToken(userToken.subject(), "N/A", List.of()));
    }

    /**
     * Starts a session for an authenticated user, whom Spring Security knows by the given authentication.
     * A session that the request already has is deleted, so an id that was known
     * before the login is worth nothing after it (session fixation).
     *
     * <p>The authentication is named by the token's subject: the session store finds a user's
     * sessions by that name, as the back-channel logout does.
     * The framework's login keeps the OpenID Connect user with its ID token, which the logout
     * at the identity provider needs.
     *
     * @param request        the request that completes the login
     * @param response       its response, which gets the session cookie
     * @param userToken      the token of the authenticated user, kept in the session
     * @param authentication the authenticated user, kept in Spring Security's context in the session
     */
    public static void start(HttpServletRequest request, HttpServletResponse response, UserToken userToken,
                             Authentication authentication) {
        end(request);
        HttpSession session = request.getSession(true);
        session.setAttribute(USER_TOKEN, userToken);
        // Present from the start: two requests that both add an attribute break the JDBC store's
        // unique key, while two that both change it don't
        session.setAttribute(INNER_TOKEN, NO_TOKEN_YET);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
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

    /** Puts the token into the request's own copy of its session, if it still has one. */
    static void keepUserToken(HttpServletRequest request, UserToken userToken) {
        Optional.ofNullable(request.getSession(false)).ifPresent(copy -> copy.setAttribute(USER_TOKEN, userToken));
    }

    static Optional<InnerToken> innerToken(HttpServletRequest request) {
        return Optional.ofNullable(request.getSession(false))
                .flatMap(session -> innerToken(session.getAttribute(INNER_TOKEN)));
    }

    static Optional<InnerToken> innerToken(Session session) {
        return innerToken((Object) session.getAttribute(INNER_TOKEN));
    }

    private static Optional<InnerToken> innerToken(Object attribute) {
        return Optional.ofNullable(attribute).filter(InnerToken.class::isInstance).map(InnerToken.class::cast);
    }

    static void replaceInnerToken(Session session, InnerToken innerToken) {
        session.setAttribute(INNER_TOKEN, innerToken);
    }

    /** Puts the token into the request's own copy of its session, if it still has one. */
    static void keepInnerToken(HttpServletRequest request, InnerToken innerToken) {
        Optional.ofNullable(request.getSession(false)).ifPresent(copy -> copy.setAttribute(INNER_TOKEN, innerToken));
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
