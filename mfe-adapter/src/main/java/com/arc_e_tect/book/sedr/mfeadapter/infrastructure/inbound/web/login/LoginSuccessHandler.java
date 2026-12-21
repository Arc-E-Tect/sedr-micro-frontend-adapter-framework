package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.UserTokens;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * Completes a login that Spring Security has validated: starts a new session with the
 * user token, and sends the user to the page that the login asked for.
 */
class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(LoginSuccessHandler.class);

    private final OAuth2AuthorizedClientRepository authorizedClients;

    LoginSuccessHandler(OAuth2AuthorizedClientRepository authorizedClients) {
        this.authorizedClients = authorizedClients;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) {
        OAuth2AuthenticationToken login = (OAuth2AuthenticationToken) authentication;
        String registrationId = login.getAuthorizedClientRegistrationId();
        OAuth2AuthorizedClient client = authorizedClients.loadAuthorizedClient(registrationId, authentication, request);
        OidcUser user = (OidcUser) authentication.getPrincipal();
        String subject = user.getSubject();
        String page = LoginRequestResolver.page(request.getSession());

        // Replaces the session of the login itself, with all that Spring Security kept in it
        // The user named by the subject, so the store finds the user's sessions by it, with the ID token
        // that the logout at the identity provider needs
        UserSession.start(request, response,
                UserTokens.of(client.getAccessToken(), client.getRefreshToken(), subject),
                new OAuth2AuthenticationToken(
                        new DefaultOidcUser(user.getAuthorities(), user.getIdToken(), user.getUserInfo(), IdTokenClaimNames.SUB),
                        login.getAuthorities(), registrationId));
        log.info("Session started for subject '{}'", subject);

        // Not sendRedirect: the server would make a path absolute with the request's Host header
        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader(HttpHeaders.LOCATION, page);
    }
}
