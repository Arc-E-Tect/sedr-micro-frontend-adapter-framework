package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The start of a login: the page it is to end on is checked and remembered, and the
 * request to the OIDC Provider is Spring Security's.
 */
@DisplayName("LoginRequestResolver")
class LoginRequestResolverTest {

    static final ClientRegistration REGISTRATION = ClientRegistration.withRegistrationId("mfa")
            .clientId("mfa")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/auth/callback")
            .scope("openid")
            .authorizationUri("https://idp.example.com/authorize")
            .tokenUri("https://idp.example.com/token")
            .build();

    private final LoginRequestResolver resolver = new LoginRequestResolver(
            new InMemoryClientRegistrationRepository(REGISTRATION), pages());

    @Test
    @DisplayName("GET /auth/login without a page → the login of the only registration, to end on the default page")
    void defaultPage() {
        MockHttpServletRequest request = login();

        OAuth2AuthorizationRequest authorization = resolver.resolve(request);

        assertThat(authorization).isNotNull();
        assertThat(authorization.getAuthorizationUri()).isEqualTo("https://idp.example.com/authorize");
        assertThat(authorization.getClientId()).isEqualTo("mfa");
        assertThat(authorization.getRedirectUri()).isEqualTo("http://localhost/auth/callback");
        assertThat(LoginRequestResolver.page(request.getSession(false))).isEqualTo("/home");
    }

    @Test
    @DisplayName("GET /auth/login with an allowed page → the login, to end on that page")
    void allowedPage() {
        MockHttpServletRequest request = login();
        request.setParameter("redirect_uri", "/persons/1");

        assertThat(resolver.resolve(request)).isNotNull();
        assertThat(LoginRequestResolver.page(request.getSession(false))).isEqualTo("/persons/1");
    }

    @Test
    @DisplayName("GET /auth/login with a page that isn't allowed → refused, without a session")
    void pageNotAllowed() {
        MockHttpServletRequest request = login();
        request.setParameter("redirect_uri", "https://evil.example.com/");

        assertThatThrownBy(() -> resolver.resolve(request)).isInstanceOf(PageNotAllowedException.class);
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    @DisplayName("another request → no login")
    void otherRequest() {
        assertThat(resolver.resolve(new MockHttpServletRequest("GET", "/auth/session"))).isNull();
        assertThat(resolver.resolve(new MockHttpServletRequest("POST", "/auth/login"))).isNull();
    }

    private static MockHttpServletRequest login() {
        return new MockHttpServletRequest("GET", "/auth/login");
    }

    private static PagesAfterLogin pages() {
        MfeAdapterProperties.Login login = new MfeAdapterProperties.Login();
        login.setDefaultRedirectUri("/home");
        login.setAllowedRedirectUris(List.of("/persons/**"));
        return new PagesAfterLogin(login);
    }
}
