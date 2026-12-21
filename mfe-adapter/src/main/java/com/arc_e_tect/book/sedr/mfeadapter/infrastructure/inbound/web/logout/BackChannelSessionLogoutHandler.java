package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.client.oidc.authentication.logout.OidcLogoutToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Optional;

/**
 * Ends the MFA's sessions that a logout token of the identity provider names (OpenID Connect
 * Back-Channel Logout 1.0), straight in Spring Session's store.
 *
 * <p>Spring Security has validated the token.
 * It names a user ({@code sub}), a session at the provider ({@code sid}), or both.
 * The store finds sessions by their user, so a token without a subject is refused with
 * {@code 400 Bad Request}.
 * With a {@code sid} only the user's sessions of that provider session end; without one, all of them.
 */
class BackChannelSessionLogoutHandler implements LogoutHandler {

    private static final Logger log = LoggerFactory.getLogger(BackChannelSessionLogoutHandler.class);
    private static final String NO_SUBJECT = """
            {"error":"invalid_request","error_description":"The logout token has no subject (sub)"}""";

    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    BackChannelSessionLogoutHandler(FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.sessions = sessions;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        OidcLogoutToken token = (OidcLogoutToken) authentication.getPrincipal();
        if (token.getSubject() == null) {
            refuse(response);
            return;
        }
        sessions.findByPrincipalName(token.getSubject()).forEach((id, session) -> {
            if (token.getSessionId() == null || token.getSessionId().equals(providerSession(session))) {
                sessions.deleteById(id);
                log.info("Session ended by the identity provider for subject '{}'", token.getSubject());
            }
        });
    }

    // The sid of the ID token that started the session; null for a session without one
    private static String providerSession(Session session) {
        return Optional.ofNullable(session.<SecurityContext>getAttribute(
                        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
                .map(SecurityContext::getAuthentication)
                .map(Authentication::getPrincipal)
                .filter(OidcUser.class::isInstance)
                .map(user -> ((OidcUser) user).getIdToken().getClaimAsString("sid"))
                .orElse(null);
    }

    private static void refuse(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        try {
            response.getWriter().write(NO_SUBJECT);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
