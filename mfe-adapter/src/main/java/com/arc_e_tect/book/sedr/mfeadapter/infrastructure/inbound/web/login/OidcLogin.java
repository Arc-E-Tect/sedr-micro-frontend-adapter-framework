package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfTokenRepository;

/**
 * The login with OpenID Connect, as a part of a Spring Security filter chain:
 * Spring Security's OAuth 2.0 login at the framework's addresses, {@code GET /auth/login}
 * and {@code /auth/callback}.
 *
 * <p>The framework's chain has it when login is on.
 * An MFA with a chain of its own adds it with {@code oidcLogin.applyTo(http)}; a chain that doesn't
 * has no login.
 *
 * <p>It is no {@code Customizer<HttpSecurity>} on purpose: Spring Security applies a bean of that type
 * to every chain of the application.
 */
public class OidcLogin {

    static final String LOGIN_PATH = "/auth/login";
    private static final String CALLBACK_PATH = "/auth/callback";

    private final ClientRegistrationRepository clientRegistrations;
    private final CsrfTokenRepository csrfTokens;
    private final PagesAfterLogin pages;
    private final OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> codeExchange;
    private final OAuth2UserService<OidcUserRequest, OidcUser> users;

    /**
     * @param clientRegistrations the login's registration
     * @param csrfTokens          the CSRF tokens, of which a login gets a new one
     * @param pages               the pages that a login may end on
     * @param codeExchange        exchanges the code of a login for the user's tokens
     * @param users               gets the user of a login
     */
    public OidcLogin(ClientRegistrationRepository clientRegistrations, CsrfTokenRepository csrfTokens,
                     PagesAfterLogin pages,
                     OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> codeExchange,
                     OAuth2UserService<OidcUserRequest, OidcUser> users) {
        this.clientRegistrations = clientRegistrations;
        this.csrfTokens = csrfTokens;
        this.pages = pages;
        this.codeExchange = codeExchange;
        this.users = users;
    }

    /**
     * Adds the login to a chain.
     *
     * @param http the chain being built
     */
    public void applyTo(HttpSecurity http) {
        LoginFailureHandler failureHandler = new LoginFailureHandler();
        // The login's own session holds the tokens only until the success handler replaces it
        OAuth2AuthorizedClientRepository authorizedClients = new HttpSessionOAuth2AuthorizedClientRepository();

        http.oauth2Login(login -> login
                .clientRegistrationRepository(clientRegistrations)
                .authorizedClientRepository(authorizedClients)
                // Without a login page Spring Security makes one, for which it asks the provider at startup
                .loginPage(LOGIN_PATH)
                .loginProcessingUrl(CALLBACK_PATH)
                .authorizationEndpoint(endpoint -> endpoint
                        .authorizationRequestResolver(new LoginRequestResolver(clientRegistrations, pages)))
                .tokenEndpoint(endpoint -> endpoint.accessTokenResponseClient(codeExchange))
                .userInfoEndpoint(endpoint -> endpoint.oidcUserService(users))
                .successHandler(new LoginSuccessHandler(authorizedClients))
                .failureHandler(failureHandler)
                // The filter that starts a login doesn't get the failure handler from the line above
                .withObjectPostProcessor(new ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter>() {
                    @Override
                    public <O extends OAuth2AuthorizationRequestRedirectFilter> O postProcess(O filter) {
                        filter.setAuthenticationFailureHandler(failureHandler);
                        return filter;
                    }
                })
                // A new CSRF token, so one that was known before the login is worth nothing after it.
                // No new id for the login's session: the success handler deletes that session, and
                // Spring Session can't delete one whose id changed in the same request
                .withObjectPostProcessor(new ObjectPostProcessor<OAuth2LoginAuthenticationFilter>() {
                    @Override
                    public <O extends OAuth2LoginAuthenticationFilter> O postProcess(O filter) {
                        filter.setSessionAuthenticationStrategy((authentication, request, response) ->
                                csrfTokens.saveToken(csrfTokens.generateToken(request), request, response));
                        return filter;
                    }
                }));
    }
}
