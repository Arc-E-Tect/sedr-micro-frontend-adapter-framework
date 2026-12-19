package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyScope;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.OidcLogin;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.PagesAfterLogin;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test of the framework's security filter chain: which requests it lets through to the
 * MFA, how it answers the others, and the login it holds, for each combination of capabilities.
 * The MFA behind the chain is a controller that answers every request with {@code 200}.
 */
@DisplayName("SecurityConfiguration")
class SecurityConfigurationTest {

    private GenericWebApplicationContext context;

    @AfterEach
    void closeContext() {
        if (context != null) {
            context.close();
        }
    }

    @Nested
    @DisplayName("with sessions off")
    class SessionsOff {

        @Test
        @DisplayName("every request reaches the MFA, without a session and without a CSRF token")
        void everyRequest() throws Exception {
            MockMvc mvc = chain(capabilities());

            mvc.perform(get("/v1/persons")).andExpect(status().isOk());
            mvc.perform(post("/v1/persons")).andExpect(status().isOk());
        }

        @Test
        @DisplayName("with gateway trust on: a scope that doesn't allow the method → 403 with problem details")
        void scopeDenied() throws Exception {
            MockMvc mvc = chain(capabilities().gatewayTrust(ApiKeyScope.READ));

            mvc.perform(get("/v1/persons")).andExpect(status().isOk());
            assertProblem(mvc.perform(post("/v1/persons")), 403, "The API key's scope does not allow this request");
        }
    }

    @Nested
    @DisplayName("with sessions on")
    class SessionsOn {

        @Test
        @DisplayName("a request without a session → 401 with problem details")
        void noSession() throws Exception {
            assertProblem(chain(capabilities().sessions()).perform(get("/v1/persons")), 401,
                    "A valid session is required");
        }

        @Test
        @DisplayName("a request with a session → reaches the MFA")
        void session() throws Exception {
            chain(capabilities().sessions()).perform(get("/v1/persons").session(userSession()))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("a session past its maximum lifetime → handled as no session: 401")
        void sessionPastMaxLifetime() throws Exception {
            MockMvc mvc = chain(capabilities().sessions().maxLifetime(Duration.ZERO));

            assertProblem(mvc.perform(get("/v1/persons").session(userSession())), 401, "A valid session is required");
        }

        @Test
        @DisplayName("a POST without a CSRF token → 403 with problem details, before the session is checked")
        void noCsrfToken() throws Exception {
            MockMvc mvc = chain(capabilities().sessions());

            assertProblem(mvc.perform(post("/v1/persons").session(userSession())), 403,
                    "A valid CSRF token is required");
            assertProblem(mvc.perform(post("/v1/persons")), 403, "A valid CSRF token is required");
        }

        @Test
        @DisplayName("with gateway trust on: a session whose scope doesn't allow the method → 403 with problem details")
        void scopeDenied() throws Exception {
            MockMvc mvc = chain(capabilities().sessions().gatewayTrust(ApiKeyScope.READ));

            mvc.perform(get("/v1/persons").session(userSession())).andExpect(status().isOk());
            assertProblem(mvc.perform(post("/v1/persons").session(userSession())
                            .cookie(new Cookie("XSRF-TOKEN", "csrf-1")).header("X-XSRF-TOKEN", "csrf-1")), 403,
                    "The API key's scope does not allow this request");
        }

        @Test
        @DisplayName("with login off: /auth/** is an ordinary path, which needs a session")
        void authPathWithLoginOff() throws Exception {
            assertProblem(chain(capabilities().sessions()).perform(get("/auth/session")), 401,
                    "A valid session is required");
        }

        @Test
        @DisplayName("with login on: /auth/** is public")
        void authPathWithLoginOn() throws Exception {
            chain(capabilities().sessions().login()).perform(get("/auth/session")).andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("with the login")
    class Login {

        @Test
        @DisplayName("GET /auth/login → 302 to the OIDC Provider")
        void startsLogin() throws Exception {
            chain(capabilities().sessions().login().oidcLogin())
                    .perform(get("/auth/login"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location",
                            org.hamcrest.Matchers.startsWith("https://idp.example.com/authorize?")));
        }

        @Test
        @DisplayName("GET /auth/login for a page that isn't allowed → 400 with problem details")
        void pageNotAllowed() throws Exception {
            assertProblem(chain(capabilities().sessions().login().oidcLogin())
                    .perform(get("/auth/login").param("redirect_uri", "https://evil.example.com/")),
                    400, "The redirect_uri is not allowed");
        }

        @Test
        @DisplayName("the callback → a new session, a new CSRF token, and 302 to the page the login asked for")
        void completesLogin() throws Exception {
            MockMvc mvc = chain(capabilities().sessions().login().oidcLogin());
            Cookie csrfBefore = new Cookie("XSRF-TOKEN", "known-before-the-login");

            MvcResult start = mvc.perform(get("/auth/login").param("redirect_uri", "/persons/1").cookie(csrfBefore))
                    .andExpect(status().isFound()).andReturn();
            MockHttpSession loginSession = (MockHttpSession) start.getRequest().getSession(false);
            String state = UriUtils.decode(UriComponentsBuilder.fromUriString(start.getResponse().getHeader("Location"))
                    .build().getQueryParams().getFirst("state"), StandardCharsets.UTF_8);

            MvcResult callback = mvc.perform(get("/auth/callback")
                            .param("code", "code-1")
                            .param("state", state)
                            .session(loginSession)
                            .cookie(csrfBefore))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/persons/1"))
                    .andReturn();

            assertThat(loginSession.isInvalid()).isTrue();
            assertThat(callback.getRequest().getSession(false)).isNotNull().isNotSameAs(loginSession);
            Cookie csrfAfter = callback.getResponse().getCookie("XSRF-TOKEN");
            assertThat(csrfAfter).isNotNull();
            assertThat(csrfAfter.getValue()).isNotEmpty().isNotEqualTo(csrfBefore.getValue());
        }
    }

    private MockMvc chain(Capabilities capabilities) {
        context = new GenericWebApplicationContext(new MockServletContext());
        new AnnotatedBeanDefinitionReader(context).register(Mfa.class, SecurityConfiguration.class);
        context.registerBean(MfeAdapterProperties.class, capabilities::properties);
        if (capabilities.sessions) {
            context.registerBean(CsrfTokenRepository.class, CookieCsrfTokenRepository::withHttpOnlyFalse);
        }
        capabilities.scope.ifPresent(scope -> context.registerBean(GatewayTrustFilter.class,
                () -> new GatewayTrustFilter(request -> Optional.of(scope), capabilities.login)));
        if (capabilities.oidcLogin) {
            context.registerBean(OidcLogin.class, () -> oidcLogin(capabilities.properties()));
            // Spring Security's login takes the decoder of the ID token from the context
            context.registerBean("idTokenDecoderFactory", JwtDecoderFactory.class,
                    () -> (JwtDecoderFactory<ClientRegistration>) registration -> idTokenDecoder(),
                    definition -> ((RootBeanDefinition) definition).setTargetType(
                            ResolvableType.forClassWithGenerics(JwtDecoderFactory.class, ClientRegistration.class)));
        }
        context.refresh();
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static final ClientRegistration REGISTRATION = ClientRegistration.withRegistrationId("mfa")
            .clientId("mfa")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/auth/callback")
            .scope("openid")
            .authorizationUri("https://idp.example.com/authorize")
            .tokenUri("https://idp.example.com/token")
            .build();

    // Stands in for the OIDC Provider: the code is exchanged for tokens, of which the ID token is the
    // nonce that the login sent, so that the decoder below can make it an ID token with that nonce
    private static OidcLogin oidcLogin(MfeAdapterProperties properties) {
        OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> codeExchange = grant ->
                OAuth2AccessTokenResponse.withToken("access-1")
                        .tokenType(OAuth2AccessToken.TokenType.BEARER)
                        .expiresIn(300)
                        .refreshToken("refresh-1")
                        .scopes(Set.of("openid"))
                        .additionalParameters(Map.of("id_token",
                                grant.getAuthorizationExchange().getAuthorizationRequest().getAdditionalParameters().get("nonce")))
                        .build();
        OAuth2UserService<OidcUserRequest, OidcUser> users =
                request -> new DefaultOidcUser(List.of(), request.getIdToken());
        return new OidcLogin(new InMemoryClientRegistrationRepository(REGISTRATION),
                CookieCsrfTokenRepository.withHttpOnlyFalse(), new PagesAfterLogin(properties.getLogin()),
                codeExchange, users);
    }

    private static JwtDecoder idTokenDecoder() {
        return value -> {
            Instant now = Instant.now();
            return Jwt.withTokenValue(value)
                    .header("alg", "none")
                    .issuer("https://idp.example.com")
                    .subject("jdoe")
                    .audience(List.of("mfa"))
                    .issuedAt(now)
                    .expiresAt(now.plusSeconds(300))
                    .claim("nonce", value)
                    .build();
        };
    }

    private static MockHttpSession userSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new TestingAuthenticationToken("jdoe", "N/A", List.of())));
        return session;
    }

    private static void assertProblem(ResultActions result, int status, String detail) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    private static Capabilities capabilities() {
        return new Capabilities();
    }

    private static final class Capabilities {
        private boolean sessions;
        private boolean login;
        private boolean oidcLogin;
        private Optional<ApiKeyScope> scope = Optional.empty();
        private Duration maxLifetime = Duration.ofHours(8);

        Capabilities sessions() {
            sessions = true;
            return this;
        }

        Capabilities login() {
            login = true;
            return this;
        }

        Capabilities oidcLogin() {
            oidcLogin = true;
            return this;
        }

        Capabilities gatewayTrust(ApiKeyScope granted) {
            scope = Optional.of(granted);
            return this;
        }

        Capabilities maxLifetime(Duration lifetime) {
            maxLifetime = lifetime;
            return this;
        }

        MfeAdapterProperties properties() {
            MfeAdapterProperties properties = new MfeAdapterProperties();
            properties.getSecurity().getSession().setEnabled(sessions);
            properties.getSecurity().getLogin().setEnabled(login);
            properties.getSecurity().getGatewayTrust().setEnabled(scope.isPresent());
            properties.getSession().setMaxLifetime(maxLifetime);
            properties.getLogin().setAllowedRedirectUris(List.of("/persons/**"));
            return properties;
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
