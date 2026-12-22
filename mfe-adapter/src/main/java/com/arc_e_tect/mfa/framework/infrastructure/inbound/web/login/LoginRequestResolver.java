package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.LoginClientRegistrations;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Starts a login at {@code GET /auth/login}: checks the page the user wants to go to
 * afterwards, remembers it in the session, and leaves the request to the OIDC Provider,
 * with its state, nonce and PKCE challenge, to Spring Security.
 */
class LoginRequestResolver implements OAuth2AuthorizationRequestResolver {

    private static final String PAGE = LoginRequestResolver.class.getName() + ".page";

    private final RequestMatcher login =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, OidcLogin.LOGIN_PATH);
    private final ClientRegistrationRepository clientRegistrations;
    private final OAuth2AuthorizationRequestResolver springResolver;
    private final PagesAfterLogin pages;

    LoginRequestResolver(ClientRegistrationRepository clientRegistrations, PagesAfterLogin pages) {
        this.clientRegistrations = clientRegistrations;
        this.springResolver = new DefaultOAuth2AuthorizationRequestResolver(clientRegistrations);
        this.pages = pages;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return login.matches(request)
                ? resolve(request, LoginClientRegistrations.only(clientRegistrations).getRegistrationId())
                : null;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        String requested = request.getParameter("redirect_uri");
        String page = requested == null ? pages.defaultPage() : requested;
        if (!pages.allows(page)) {
            throw new PageNotAllowedException();
        }
        OAuth2AuthorizationRequest authorizationRequest = springResolver.resolve(request, registrationId);
        request.getSession().setAttribute(PAGE, page);
        return authorizationRequest;
    }

    /** The page that the login in this session asked for. */
    static String page(HttpSession session) {
        return (String) session.getAttribute(PAGE);
    }
}
