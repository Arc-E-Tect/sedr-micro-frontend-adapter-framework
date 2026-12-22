package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.SecurityConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test of where the login is: in the chains that add it, and in no other.
 */
@DisplayName("OidcLogin")
class OidcLoginTest {

    private static final ClientRegistration REGISTRATION = ClientRegistration.withRegistrationId("mfa")
            .clientId("mfa")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/auth/callback")
            .scope("openid")
            .authorizationUri("https://idp.example.com/authorize")
            .tokenUri("https://idp.example.com/token")
            .build();

    private GenericWebApplicationContext context;

    @AfterEach
    void closeContext() {
        context.close();
    }

    @Test
    @DisplayName("the framework's chain, with login on → has the login")
    void frameworkChain() throws Exception {
        MockMvc mvc = application(SecurityConfiguration.class);

        mvc.perform(get("/auth/login"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", startsWith("https://idp.example.com/authorize?")));
    }

    @Test
    @DisplayName("chains of the MFA's own → only the chain that applies the login has it")
    void chainsOfTheMfa() throws Exception {
        MockMvc mvc = application(ChainsOfTheMfa.class);

        // Without the login, Spring Security's default answer to a request without a user
        mvc.perform(get("/admin/settings")).andExpect(status().isForbidden());
        mvc.perform(get("/auth/login"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", startsWith("https://idp.example.com/authorize?")));
    }

    private MockMvc application(Class<?> security) {
        MfeAdapterProperties properties = new MfeAdapterProperties();
        properties.getSecurity().getSession().setEnabled(true);
        properties.getSecurity().getLogin().setEnabled(true);

        context = new GenericWebApplicationContext(new MockServletContext());
        new AnnotatedBeanDefinitionReader(context).register(Mfa.class, security);
        context.registerBean(MfeAdapterProperties.class, () -> properties);
        context.registerBean(CsrfTokenRepository.class, CookieCsrfTokenRepository::withHttpOnlyFalse);
        context.registerBean(OidcLogin.class, () -> new OidcLogin(new InMemoryClientRegistrationRepository(REGISTRATION),
                CookieCsrfTokenRepository.withHttpOnlyFalse(), new PagesAfterLogin(properties.getLogin()),
                grant -> {
                    throw new AssertionError("no callback expected");
                },
                request -> {
                    throw new AssertionError("no callback expected");
                }));
        context.refresh();
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // An MFA with two chains: one for its administration, without the login, and one with it
    @EnableWebSecurity
    static class ChainsOfTheMfa {

        @Bean
        @Order(1)
        SecurityFilterChain administration(HttpSecurity http) {
            return http.securityMatcher("/admin/**")
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .build();
        }

        @Bean
        @Order(2)
        SecurityFilterChain application(HttpSecurity http, OidcLogin oidcLogin) {
            oidcLogin.applyTo(http);
            return http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated()).build();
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
