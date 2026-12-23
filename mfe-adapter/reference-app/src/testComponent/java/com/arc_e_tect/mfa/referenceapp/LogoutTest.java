package com.arc_e_tect.mfa.referenceapp;

import com.arc_e_tect.mfa.framework.domain.model.ProxiedResponse;
import com.arc_e_tect.mfa.framework.domain.port.inbound.HandleRequestUseCase;
import com.github.tomakehurst.wiremock.http.Fault;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.x509;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The logout in the running application, against a stubbed identity provider
 * ({@link StubIdentityProvider}): the MFA's own session always ends; with RP-Initiated Logout
 * the browser goes on to end the provider's session, and with Back-Channel Logout the provider
 * can end the MFA's sessions.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("The logout")
class LogoutTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";
    private static final String GOODBYE = "https://mfe.example.com/goodbye";
    private static final String BACK_CHANNEL = "/logout/connect/back-channel/oidc";
    private static final StubIdentityProvider identityProvider = new StubIdentityProvider();

    @DynamicPropertySource
    static void identityProvider(DynamicPropertyRegistry registry) {
        identityProvider.register(registry);
    }

    @AfterAll
    static void stopIdentityProvider() {
        identityProvider.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private HandleRequestUseCase handleRequestUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM SPRING_SESSION");
        mockMvc = TestSessions.mockMvc(context);
        identityProvider.reset();
        given(handleRequestUseCase.handle(any(), any()))
                .willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Nested
    @DisplayName("by default")
    class ByDefault {

        @Test
        @DisplayName("ends the MFA's session and answers 204: no redirect to the identity provider")
        void endsOnlyTheMfasSession() throws Exception {
            Cookie session = login();

            mockMvc.perform(post("/auth/logout").cookie(session).with(TestSessions.csrfToken()))
                    .andExpect(status().isNoContent())
                    .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

            assertThat(identityProvider.revocationRequests()).isNotEmpty();
            assertThat(storedSessions()).isZero();
        }

        @Test
        @DisplayName("takes no logout token from the identity provider: the request is an ordinary write, and the session stays")
        void noBackChannelLogout() throws Exception {
            Cookie session = login();

            backChannelLogout(identityProvider.logoutToken(claims -> claims)).andExpect(status().isForbidden());

            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("serves the CSRF token for a logout form, at GET /auth/csrf")
    class CsrfTokenForAForm {

        @Test
        @DisplayName("masked, with the names of its header and form field, not to be cached")
        void masked() throws Exception {
            MockHttpServletResponse response = mockMvc.perform(get("/auth/csrf"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.headerName").value(TestSessions.CSRF_HEADER))
                    .andExpect(jsonPath("$.parameterName").value("_csrf"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL,
                            org.hamcrest.Matchers.containsString("no-store")))
                    .andReturn().getResponse();

            String masked = JsonPath.read(response.getContentAsString(), "$.token");
            Cookie cookie = TestSessions.cookie(response, TestSessions.CSRF_COOKIE_NAME);
            assertThat(cookie).isNotNull();
            assertThat(masked).isNotBlank().isNotEqualTo(cookie.getValue());
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.login.provider-logout.enabled=true",
            "mfe-adapter.login.provider-logout.post-logout-redirect-uri=" + GOODBYE})
    @DisplayName("with RP-Initiated Logout")
    class ProviderLogout {

        @Test
        @DisplayName("ends the MFA's session, then sends the browser to the end_session_endpoint with the login's ID token and the configured page")
        void sendsTheBrowserToTheProvider() throws Exception {
            Cookie session = login();
            String idToken = identityProvider.lastIdToken();

            String location = logoutForm(session)
                    .andExpect(status().isFound())
                    .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);

            assertThat(location).startsWith(identityProvider.endSessionUri() + "?");
            assertThat(parameters(location))
                    .containsEntry("id_token_hint", idToken)
                    .containsEntry("post_logout_redirect_uri", GOODBYE);
            assertThat(identityProvider.revocationRequests()).isNotEmpty();
            assertThat(storedSessions()).isZero();
            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("also when the identity provider can't revoke the token")
        void whenRevocationFails() throws Exception {
            Cookie session = login();
            identityProvider.revocationAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

            logoutForm(session)
                    .andExpect(status().isFound())
                    .andExpect(header().string(HttpHeaders.LOCATION,
                            org.hamcrest.Matchers.startsWith(identityProvider.endSessionUri() + "?")));

            assertThat(storedSessions()).isZero();
        }

        @Test
        @DisplayName("without a session: straight to the configured page")
        void withoutSession() throws Exception {
            logoutForm(null)
                    .andExpect(status().isFound())
                    .andExpect(header().string(HttpHeaders.LOCATION, GOODBYE));

            assertThat(identityProvider.revocationRequests()).isEmpty();
        }

        @Test
        @DisplayName("refuses a form with the CSRF cookie's own value instead of the masked token, and the session stays")
        void unmaskedTokenInForm() throws Exception {
            Cookie session = login();
            FormToken token = formToken();

            mockMvc.perform(post("/auth/logout").cookie(session, token.cookie())
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .param("_csrf", token.cookie().getValue()))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isOk());
        }

        @Test
        @DisplayName("an MFE that logs out by XHR, with the token in the header, gets the same redirect")
        void xhr() throws Exception {
            Cookie session = login();

            mockMvc.perform(post("/auth/logout").cookie(session).with(TestSessions.csrfToken()))
                    .andExpect(status().isFound())
                    .andExpect(header().string(HttpHeaders.LOCATION,
                            org.hamcrest.Matchers.startsWith(identityProvider.endSessionUri() + "?")));
        }

        // A property of its own gives it a context of its own, whose client registration reads the
        // discovery document only after the provider has dropped the endpoint
        @Nested
        @TestPropertySource(properties = "mfe-adapter.login.allowed-redirect-uris=/no-end-session")
        @DisplayName("at a provider without an end_session_endpoint")
        class WithoutEndSessionEndpoint {

            @BeforeEach
            void providerWithoutEndSession() {
                identityProvider.hasNoEndSessionEndpoint();
            }

            @Test
            @DisplayName("ends the MFA's session and sends the browser to the configured page")
            void toTheConfiguredPage() throws Exception {
                Cookie session = login();

                logoutForm(session)
                        .andExpect(status().isFound())
                        .andExpect(header().string(HttpHeaders.LOCATION, GOODBYE));

                assertThat(storedSessions()).isZero();
            }
        }
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.login.back-channel-logout.enabled=true")
    @DisplayName("with Back-Channel Logout")
    class BackChannelLogout {

        @Test
        @DisplayName("a logout token of the provider ends the session it names, and no other")
        void endsTheNamedSession() throws Exception {
            Cookie named = login();
            identityProvider.nextLoginsHaveProviderSession("provider-session-2");
            Cookie other = login();

            backChannelLogout(identityProvider.logoutToken(claims -> claims)).andExpect(status().isOk());

            mockMvc.perform(get(PATH).cookie(named)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(PATH).cookie(other)).andExpect(status().isOk());
            assertThat(storedSessions()).isOne();
        }

        @Test
        @DisplayName("a logout token without a sid ends every session of its subject")
        void endsEverySessionOfTheSubject() throws Exception {
            login();
            identityProvider.nextLoginsHaveProviderSession("provider-session-2");
            login();

            backChannelLogout(identityProvider.logoutToken(claims -> claims.claim("sid", null)))
                    .andExpect(status().isOk());

            assertThat(storedSessions()).isZero();
        }

        @Test
        @DisplayName("a logout token with a sid but no subject is refused with 400, and the session stays")
        void sidWithoutSubject() throws Exception {
            Cookie session = login();

            backChannelLogout(identityProvider.logoutToken(claims -> claims.subject(null)))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isOk());
        }

        @Test
        @DisplayName("a logout token signed by another key is refused with 400, and the session stays")
        void signedByAnother() throws Exception {
            Cookie session = login();

            backChannelLogout(identityProvider.logoutTokenSignedByAnother()).andExpect(status().isBadRequest());

            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isOk());
        }

        @Test
        @DisplayName("a logout token for another client, with a nonce, without the logout event or from another issuer is refused with 400")
        void invalidClaims() throws Exception {
            Cookie session = login();

            backChannelLogout(identityProvider.logoutToken(claims -> claims.audience("another-client")))
                    .andExpect(status().isBadRequest());
            backChannelLogout(identityProvider.logoutToken(claims -> claims.claim("nonce", "n-1")))
                    .andExpect(status().isBadRequest());
            backChannelLogout(identityProvider.logoutToken(claims -> claims.claim("events", Map.of())))
                    .andExpect(status().isBadRequest());
            backChannelLogout(identityProvider.logoutToken(claims -> claims.issuer("https://another.example.com")))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isOk());
        }
    }

    // The provider calls the MFA directly, not through the API gateway: it has a client certificate of its own,
    // which isn't a gateway's, and sends none of the gateway's headers. The back-channel logout works only because
    // Spring Security answers it before the gateway-trust filter (#176).
    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.login.back-channel-logout.enabled=true",
            "mfe-adapter.security.gateway-trust.enabled=true",
            "mfe-adapter.api-gateway.trusted-subjects=api-gateway"})
    @DisplayName("with Back-Channel Logout and gateway trust")
    class BackChannelLogoutWithGatewayTrust {

        @Test
        @DisplayName("the provider's logout token, with its own certificate and without the gateway's headers, ends the session it names")
        void endsTheSessionWithoutTheGateway() throws Exception {
            Cookie session = login();

            mockMvc.perform(fromProvider(identityProvider.logoutToken(claims -> claims))).andExpect(status().isOk());

            mockMvc.perform(GatewayTrustTest.fromGateway(get(PATH).cookie(session), "CN=api-gateway", "READ"))
                    .andExpect(status().isUnauthorized());
            assertThat(storedSessions()).isZero();
        }

        @Test
        @DisplayName("a logout token signed by another key is still refused with 400, and the session stays")
        void invalidLogoutToken() throws Exception {
            Cookie session = login();

            mockMvc.perform(fromProvider(identityProvider.logoutTokenSignedByAnother())).andExpect(status().isBadRequest());

            mockMvc.perform(GatewayTrustTest.fromGateway(get(PATH).cookie(session), "CN=api-gateway", "READ"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("an ordinary request without the gateway's proof still gets 403, also with the provider's certificate")
        void ordinaryRequestWithoutTheGateway() throws Exception {
            Cookie session = login();

            mockMvc.perform(get(PATH).cookie(session)).andExpect(status().isForbidden());
            mockMvc.perform(get(PATH).cookie(session).with(x509(GatewayTrustTest.certificate("CN=keycloak"))))
                    .andExpect(status().isForbidden());
        }

        private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder fromProvider(String logoutToken) {
            return post(BACK_CHANNEL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .param("logout_token", logoutToken)
                    .with(x509(GatewayTrustTest.certificate("CN=keycloak")));
        }
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private Cookie login() throws Exception {
        MockHttpServletResponse response = identityProvider.login(mockMvc, null);
        assertThat(response.getStatus()).isEqualTo(302);
        return response.getCookie(TestSessions.COOKIE_NAME);
    }

    private record FormToken(Cookie cookie, String masked) {
    }

    private FormToken formToken() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk()).andReturn().getResponse();
        return new FormToken(TestSessions.cookie(response, TestSessions.CSRF_COOKIE_NAME),
                JsonPath.read(response.getContentAsString(), "$.token"));
    }

    // The logout as a browser submits a form: the masked token of GET /auth/csrf in the _csrf field
    private ResultActions logoutForm(Cookie session) throws Exception {
        FormToken token = formToken();
        var request = post("/auth/logout").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("_csrf", token.masked());
        return mockMvc.perform(session == null ? request.cookie(token.cookie()) : request.cookie(session, token.cookie()));
    }

    // The provider calls the MFA directly, without the browser's cookies or a CSRF token
    private ResultActions backChannelLogout(String logoutToken) throws Exception {
        return mockMvc.perform(post(BACK_CHANNEL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("logout_token", logoutToken));
    }

    private static Map<String, String> parameters(String location) {
        Map<String, String> decoded = new java.util.HashMap<>();
        UriComponentsBuilder.fromUriString(location).build().getQueryParams().toSingleValueMap()
                .forEach((name, value) -> decoded.put(name, URLDecoder.decode(value, StandardCharsets.UTF_8)));
        return decoded;
    }

    private Integer storedSessions() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
    }
}
