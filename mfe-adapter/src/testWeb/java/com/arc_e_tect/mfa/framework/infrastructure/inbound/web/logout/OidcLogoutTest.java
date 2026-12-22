package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.SecurityConfiguration;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test of the logout: in the chains that add it, and with each of its parts switched on.
 */
@DisplayName("OidcLogout")
class OidcLogoutTest {

    private static final String GOODBYE = "https://mfe.example.com/goodbye";
    private static final UserToken USER_TOKEN = new UserToken("tok", Instant.now().plusSeconds(300), "jdoe");
    private static final ClientRegistration REGISTRATION = ClientRegistration.withRegistrationId("mfa")
            .clientId("mfa")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("https://mfe.example.com/auth/callback")
            .scope("openid")
            .authorizationUri("https://idp.example.com/authorize")
            .tokenUri("https://idp.example.com/token")
            .jwkSetUri("https://idp.example.com/keys")
            .issuerUri("https://idp.example.com")
            .providerConfigurationMetadata(Map.of("end_session_endpoint", "https://idp.example.com/logout"))
            .build();

    private final LogoutUserUseCase logoutUserUseCase = mock(LogoutUserUseCase.class);
    @SuppressWarnings("unchecked")
    private final FindByIndexNameSessionRepository<Session> sessions = mock(FindByIndexNameSessionRepository.class);
    private GenericWebApplicationContext context;

    @AfterEach
    void closeContext() {
        context.close();
    }

    @Test
    @DisplayName("by default → POST /auth/logout logs the session's user out, ends the session and answers 204")
    void byDefault() throws Exception {
        MockMvc mvc = application(SecurityConfiguration.class, null, null);

        mvc.perform(post("/auth/logout").with(csrf()).with(session()))
                .andExpect(status().isNoContent())
                .andExpect(header().doesNotExist("Location"));

        verify(logoutUserUseCase).logout(USER_TOKEN);
    }

    @Test
    @DisplayName("with RP-Initiated Logout → 302 to the end_session_endpoint, with the ID token and the configured page")
    void providerLogout() throws Exception {
        MockMvc mvc = application(SecurityConfiguration.class, GOODBYE, null);

        mvc.perform(post("/auth/logout").with(csrf()).with(session())
                        .with(oidcLogin().clientRegistration(REGISTRATION).idToken(token -> token.tokenValue("id-token-1"))))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("https://idp.example.com/logout?id_token_hint=id-token-1"
                        + "&post_logout_redirect_uri=https://mfe.example.com/goodbye"));

        verify(logoutUserUseCase).logout(USER_TOKEN);
    }

    @Test
    @DisplayName("with RP-Initiated Logout, without a login → 302 to the configured page")
    void providerLogoutWithoutLogin() throws Exception {
        MockMvc mvc = application(SecurityConfiguration.class, GOODBYE, null);

        mvc.perform(post("/auth/logout").with(csrf()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(GOODBYE));

        verify(logoutUserUseCase, never()).logout(any());
    }

    @Test
    @DisplayName("with Back-Channel Logout → POST /logout/connect/back-channel/{registration} takes a logout token, and refuses one it can't read")
    void backChannelLogout() throws Exception {
        MockMvc mvc = application(SecurityConfiguration.class, null, sessions);

        mvc.perform(post("/logout/connect/back-channel/mfa").param("logout_token", "not-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("invalid_request")));
    }

    @Test
    @DisplayName("without Back-Channel Logout → no endpoint for a logout token: the request is an ordinary write, without a CSRF token")
    void noBackChannelLogout() throws Exception {
        MockMvc mvc = application(SecurityConfiguration.class, null, null);

        mvc.perform(post("/logout/connect/back-channel/mfa").param("logout_token", "not-a-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("chains of the MFA's own → the chain that applies the logout has it")
    void chainOfTheMfa() throws Exception {
        MockMvc mvc = application(ChainOfTheMfa.class, null, null);

        mvc.perform(post("/auth/logout").with(csrf()).with(session())).andExpect(status().isNoContent());

        verify(logoutUserUseCase).logout(USER_TOKEN);
    }

    private static RequestPostProcessor session() {
        return request -> {
            UserSession.start(request, new MockHttpServletResponse(), USER_TOKEN);
            return request;
        };
    }

    private MockMvc application(Class<?> security, String postLogoutRedirectUri,
                                FindByIndexNameSessionRepository<? extends Session> backChannelSessions) {
        MfeAdapterProperties properties = new MfeAdapterProperties();
        properties.getSecurity().getSession().setEnabled(true);
        properties.getSecurity().getLogin().setEnabled(true);

        context = new GenericWebApplicationContext(new MockServletContext());
        new AnnotatedBeanDefinitionReader(context).register(Mfa.class, security);
        context.registerBean(MfeAdapterProperties.class, () -> properties);
        context.registerBean(CsrfTokenRepository.class, CookieCsrfTokenRepository::withHttpOnlyFalse);
        context.registerBean(OidcLogout.class, () -> new OidcLogout(new InMemoryClientRegistrationRepository(REGISTRATION),
                logoutUserUseCase, postLogoutRedirectUri, backChannelSessions));
        context.refresh();
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @EnableWebSecurity
    static class ChainOfTheMfa {

        @Bean
        @Order(1)
        SecurityFilterChain application(HttpSecurity http, OidcLogout oidcLogout) {
            oidcLogout.applyTo(http);
            return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
        }
    }

    @EnableWebMvc
    @RestController
    static class Mfa {

        @RequestMapping("/**")
        String answer() {
            return "the MFA";
        }
    }
}
