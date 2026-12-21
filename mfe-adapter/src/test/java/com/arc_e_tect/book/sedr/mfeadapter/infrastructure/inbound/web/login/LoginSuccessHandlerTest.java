package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The end of a login that Spring Security validated: a new session with the user's tokens, and
 * the user sent to the page the login asked for.
 */
@DisplayName("LoginSuccessHandler")
class LoginSuccessHandlerTest {

    private static final Instant NOW = Instant.now();

    @Test
    @DisplayName("a new session with the user's tokens and Spring Security's context; the login's session is gone")
    void startsSession() {
        MockHttpServletRequest request = callbackOfLoginTo("/persons/1");
        MockHttpSession loginSession = (MockHttpSession) request.getSession(false);
        OAuth2AuthenticationToken authentication = authentication();
        OAuth2AuthorizedClientRepository authorizedClients = authorizedClients(authentication, request);

        new LoginSuccessHandler(authorizedClients).onAuthenticationSuccess(request, new MockHttpServletResponse(), authentication);

        assertThat(loginSession.isInvalid()).isTrue();
        assertThat(request.getSession(false)).isNotSameAs(loginSession);
        UserToken userToken = UserSession.userToken(request).orElseThrow();
        assertThat(userToken.tokenValue()).isEqualTo("access-1");
        assertThat(userToken.refreshToken()).isEqualTo("refresh-1");
        assertThat(userToken.subject()).isEqualTo("jdoe");
        SecurityContext context = (SecurityContext) request.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(context.getAuthentication().getName()).isEqualTo("jdoe");
    }

    @Test
    @DisplayName("the session's context holds the OIDC user with the ID token, for the logout, named by its subject whatever the name attribute")
    void contextHoldsOidcUser() {
        MockHttpServletRequest request = callbackOfLoginTo("/persons/1");
        OidcIdToken idToken = new OidcIdToken("id-1", NOW, NOW.plusSeconds(300),
                Map.of("sub", "jdoe", "sid", "provider-session-1", "preferred_username", "john"));
        OAuth2AuthenticationToken authentication = new OAuth2AuthenticationToken(
                new DefaultOidcUser(List.of(), idToken, "preferred_username"), List.of(), "mfa");

        new LoginSuccessHandler(authorizedClients(authentication, request))
                .onAuthenticationSuccess(request, new MockHttpServletResponse(), authentication);

        SecurityContext context = (SecurityContext) request.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        OAuth2AuthenticationToken kept = (OAuth2AuthenticationToken) context.getAuthentication();
        assertThat(kept.getName()).isEqualTo("jdoe");
        assertThat(kept.getAuthorizedClientRegistrationId()).isEqualTo("mfa");
        OidcUser user = (OidcUser) kept.getPrincipal();
        assertThat(user.getIdToken().getTokenValue()).isEqualTo("id-1");
        assertThat(user.getIdToken().getClaimAsString("sid")).isEqualTo("provider-session-1");
    }

    @Test
    @DisplayName("302 to the page that the login asked for, as written")
    void redirectsToPage() {
        MockHttpServletRequest request = callbackOfLoginTo("/persons/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        OAuth2AuthenticationToken authentication = authentication();

        new LoginSuccessHandler(authorizedClients(authentication, request))
                .onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getHeader("Location")).isEqualTo("/persons/1");
    }

    // The callback has the session in which the start of the login remembered the page
    private static MockHttpServletRequest callbackOfLoginTo(String page) {
        MfeAdapterProperties.Login login = new MfeAdapterProperties.Login();
        login.setAllowedRedirectUris(List.of(page));
        MockHttpServletRequest start = new MockHttpServletRequest("GET", "/auth/login");
        start.setParameter("redirect_uri", page);
        new LoginRequestResolver(new InMemoryClientRegistrationRepository(LoginRequestResolverTest.REGISTRATION),
                new PagesAfterLogin(login)).resolve(start);

        MockHttpServletRequest callback = new MockHttpServletRequest("GET", "/auth/callback");
        callback.setSession(start.getSession(false));
        return callback;
    }

    private static OAuth2AuthenticationToken authentication() {
        OidcIdToken idToken = new OidcIdToken("id-1", NOW, NOW.plusSeconds(300), Map.of("sub", "jdoe"));
        return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(), idToken), List.of(), "mfa");
    }

    private static OAuth2AuthorizedClientRepository authorizedClients(OAuth2AuthenticationToken authentication,
                                                                       MockHttpServletRequest request) {
        OAuth2AuthorizedClientRepository authorizedClients = new HttpSessionOAuth2AuthorizedClientRepository();
        authorizedClients.saveAuthorizedClient(new OAuth2AuthorizedClient(LoginRequestResolverTest.REGISTRATION, "jdoe",
                        new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-1", NOW, NOW.plusSeconds(300)),
                        new OAuth2RefreshToken("refresh-1", NOW)),
                authentication, request, new MockHttpServletResponse());
        return authorizedClients;
    }
}
