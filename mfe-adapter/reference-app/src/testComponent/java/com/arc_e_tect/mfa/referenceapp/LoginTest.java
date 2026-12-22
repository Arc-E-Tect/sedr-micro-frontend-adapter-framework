package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.referencemfa.StubIdentityProvider.Start;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The login in the running application: the MFA's own OpenID Connect client against
 * a stubbed provider ({@link StubIdentityProvider}).
 * Only the request pipeline behind the login is mocked.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("The login")
class LoginTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";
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

    @MockitoBean
    private HandleRequestUseCase handleRequestUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        identityProvider.reset();
        mockMvc = TestSessions.mockMvc(context);
        given(handleRequestUseCase.handle(any(), any()))
                .willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Nested
    @DisplayName("starts with a redirect to the identity provider that")
    class Redirect {

        @Test
        @DisplayName("goes to the authorization endpoint of the discovery document, for this client and callback")
        void followsDiscovery() throws Exception {
            Start start = start();

            assertThat(start.location()).startsWith(identityProvider.authorizationUri() + "?");
            assertThat(start.parameters())
                    .containsEntry("response_type", "code")
                    .containsEntry("client_id", StubIdentityProvider.CLIENT_ID)
                    .containsEntry("redirect_uri", StubIdentityProvider.REDIRECT_URI);
            assertThat(start.parameters().get("scope").split(" ")).contains("openid");
        }

        @Test
        @DisplayName("takes the callback address from the configuration, whatever the request's Host header says")
        void ignoresHostHeader() throws Exception {
            String location = mockMvc.perform(get("/auth/login").header("Host", "evil.example"))
                    .andExpect(status().isFound())
                    .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);

            assertThat(location).contains("mfe.example.com").doesNotContain("evil.example");
        }

        @Test
        @DisplayName("carries state, a nonce and a PKCE challenge, which are new for every login")
        void carriesStateNonceAndChallenge() throws Exception {
            Start first = start();
            Start second = start();

            assertThat(first.parameters()).containsEntry("code_challenge_method", "S256");
            for (String parameter : new String[]{"state", "nonce", "code_challenge"}) {
                assertThat(first.parameters().get(parameter)).as(parameter)
                        .isNotBlank()
                        .isNotEqualTo(second.parameters().get(parameter));
            }
        }

        @Nested
        @TestPropertySource(properties = "spring.security.oauth2.client.provider.oidc.authorization-uri="
                + "https://login.example.com/authorize")
        @DisplayName("with an authorization address of its own for the browser")
        class BrowserAddress {

            @Test
            @DisplayName("goes there, while the MFA keeps using the discovered addresses")
            void goesToConfiguredAddress() throws Exception {
                assertThat(start().location()).startsWith("https://login.example.com/authorize?");

                assertThat(identityProvider.login(mockMvc, null).getStatus()).isEqualTo(302);
            }
        }
    }

    @Nested
    @DisplayName("ends with a callback that")
    class Callback {

        @Test
        @DisplayName("exchanges the code as this client, with the verifier of the PKCE challenge")
        void exchangesCode() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce());

            callback(start, start.state()).andExpect(status().isFound());

            assertThat(identityProvider.tokenRequests()).hasSize(1);
            LoggedRequest request = identityProvider.tokenRequests().getFirst();
            Map<String, String> form = StubIdentityProvider.form(request);
            assertThat(form)
                    .containsEntry("grant_type", "authorization_code")
                    .containsEntry("code", "code")
                    .containsEntry("redirect_uri", StubIdentityProvider.REDIRECT_URI);
            assertThat(s256(form.get("code_verifier"))).isEqualTo(start.parameters().get("code_challenge"));
            assertThat(request.getHeader("Authorization")).isEqualTo("Basic " + Base64.getEncoder()
                    .encodeToString((StubIdentityProvider.CLIENT_ID + ":" + StubIdentityProvider.CLIENT_SECRET)
                            .getBytes(StandardCharsets.UTF_8)));
        }

        @Test
        @DisplayName("starts a session with the access token, its expiry and the subject of the ID token")
        void startsSession() throws Exception {
            MockHttpServletResponse response = identityProvider.login(mockMvc, null);

            assertThat(response.getStatus()).isEqualTo(302);
            mockMvc.perform(get(PATH).cookie(response.getCookie(TestSessions.COOKIE_NAME)))
                    .andExpect(status().isOk());
            ArgumentCaptor<UserToken> userToken = ArgumentCaptor.captor();
            then(handleRequestUseCase).should().handle(any(), userToken.capture());
            assertThat(userToken.getValue().tokenValue()).isEqualTo(StubIdentityProvider.ACCESS_TOKEN);
            assertThat(userToken.getValue().subject()).isEqualTo(StubIdentityProvider.SUBJECT);
            assertThat(userToken.getValue().expiresAt())
                    .isCloseTo(Instant.now().plusSeconds(600), within(Duration.ofSeconds(30)));
        }
    }

    @Nested
    @DisplayName("is refused with 401 problem details, and no session, when")
    class Refused {

        @Test
        @DisplayName("the callback has another state than the login")
        void wrongState() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce());

            expectRefused(start, callback(start, "another-state"));

            assertThat(identityProvider.tokenRequests()).isEmpty();
        }

        @Test
        @DisplayName("the callback comes from a browser that didn't start the login")
        void anotherBrowser() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce());

            expectProblem(mockMvc.perform(get("/auth/callback")
                    .queryParam("code", "code").queryParam("state", start.state())), 401, "The login failed");

            assertThat(identityProvider.tokenRequests()).isEmpty();
        }

        @Test
        @DisplayName("the callback has neither a code nor an error")
        void emptyCallback() throws Exception {
            expectProblem(mockMvc.perform(get("/auth/callback")), 401, "The login failed");
        }

        @Test
        @DisplayName("the same callback comes a second time")
        void replayedCallback() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce());
            callback(start, start.state()).andExpect(status().isFound());

            expectRefused(start, callback(start, start.state()));
        }

        @Test
        @DisplayName("the provider reports an error, which isn't repeated to the browser")
        void providerError() throws Exception {
            Start start = start();

            ResultActions result = mockMvc.perform(StubIdentityProvider.callback(start)
                    .queryParam("error", "access_denied")
                    .queryParam("error_description", "injected text")
                    .queryParam("state", start.state()));

            expectRefused(start, result);
            assertThat(result.andReturn().getResponse().getContentAsString()).doesNotContain("injected text");
        }

        @Test
        @DisplayName("the provider refuses the code")
        void refusedCode() throws Exception {
            Start start = start();
            identityProvider.tokenEndpointAnswers(aResponse().withStatus(400)
                    .withHeader("Content-Type", "application/json").withBody("{\"error\":\"invalid_grant\"}"));

            expectRefused(start, callback(start, start.state()));
        }

        @Test
        @DisplayName("the ID token isn't signed by the provider")
        void wrongSignature() throws Exception {
            Start start = start();
            identityProvider.grantsTokensSignedByAnother(start.nonce());

            expectRefused(start, callback(start, start.state()));
        }

        @Test
        @DisplayName("the ID token has another issuer")
        void wrongIssuer() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce(), claims -> claims.issuer("https://evil.example"));

            expectRefused(start, callback(start, start.state()));
        }

        @Test
        @DisplayName("the ID token is meant for another client")
        void wrongAudience() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce(), claims -> claims.audience("another-client"));

            expectRefused(start, callback(start, start.state()));
        }

        @Test
        @DisplayName("the ID token has the nonce of another login")
        void wrongNonce() throws Exception {
            Start start = start();
            identityProvider.grantsTokens("another-nonce");

            expectRefused(start, callback(start, start.state()));
        }

        @Test
        @DisplayName("the ID token has expired")
        void expired() throws Exception {
            Start start = start();
            identityProvider.grantsTokens(start.nonce(), claims -> claims
                    .issueTime(Date.from(Instant.now().minusSeconds(7200)))
                    .expirationTime(Date.from(Instant.now().minusSeconds(3600))));

            expectRefused(start, callback(start, start.state()));
        }

        private void expectRefused(Start start, ResultActions result) throws Exception {
            expectProblem(result, 401, "The login failed");
            mockMvc.perform(StubIdentityProvider.withCookies(get("/auth/session"), start.cookies()))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("uses the application's own beans for Spring Security's plug points:")
    class PlugPoints {

        @Test
        @DisplayName("the client that exchanges the code, and the service that gets the user")
        void ownClients() throws Exception {
            assertThat(identityProvider.login(mockMvc, null).getStatus()).isEqualTo(302);

            assertThat(OwnClients.used).containsExactly("code exchange", "user service");
        }

        @TestConfiguration
        static class OwnClients {

            private static final List<String> used = new ArrayList<>();

            @Bean
            OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> ownCodeExchange() {
                RestClientAuthorizationCodeTokenResponseClient client = new RestClientAuthorizationCodeTokenResponseClient();
                return request -> {
                    used.add("code exchange");
                    return client.getTokenResponse(request);
                };
            }

            @Bean
            OAuth2UserService<OidcUserRequest, OidcUser> ownUserService() {
                OidcUserService service = new OidcUserService();
                return request -> {
                    used.add("user service");
                    return service.loadUser(request);
                };
            }
        }
    }

    @Nested
    @DisplayName("reports a failing identity provider:")
    class ProviderFailure {

        @Test
        @DisplayName("503 when the token endpoint can't be reached")
        void tokenEndpointUnreachable() throws Exception {
            Start start = start();
            identityProvider.tokenEndpointAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

            expectProblem(callback(start, start.state()), 503, "The OIDC provider is unavailable");
        }

        @Test
        @DisplayName("502 when the token endpoint fails")
        void tokenEndpointFails() throws Exception {
            Start start = start();
            identityProvider.tokenEndpointAnswers(aResponse().withStatus(500));

            expectProblem(callback(start, start.state()), 502, "The OIDC provider returned an unusable response");
        }

        // The signing keys are read once and kept, so this test needs an application of its own
        @Nested
        @TestPropertySource(properties = "spring.application.name=without-signing-keys")
        @DisplayName("before it has handed out its signing keys")
        class NoKeys {

            @Test
            @DisplayName("502 when it doesn't hand them out")
            void keysFail() throws Exception {
                Start start = start();
                identityProvider.grantsTokens(start.nonce());
                identityProvider.keysAnswer(aResponse().withStatus(500));

                expectProblem(callback(start, start.state()),
                        502, "The OIDC provider returned an unusable response");
            }
        }

        // The discovery document is read once and kept, so these tests need an application of their own too
        @Nested
        @TestPropertySource(properties = "spring.application.name=without-provider")
        @DisplayName("while it is down when the MFA starts")
        class Down {

            @Test
            @DisplayName("503 until it answers, and then the login works without a restart of the MFA")
            void unreachableAndBack() throws Exception {
                identityProvider.discoveryIsUnreachable();
                expectProblem(mockMvc.perform(get("/auth/login")), 503, "The OIDC provider is unavailable");

                identityProvider.reset();
                assertThat(identityProvider.login(mockMvc, null).getStatus()).isEqualTo(302);
            }
        }

        @Nested
        @TestPropertySource(properties = "spring.application.name=another-issuer")
        @DisplayName("when its discovery document belongs to another issuer")
        class AnotherIssuer {

            @Test
            @DisplayName("502")
            void anotherIssuer() throws Exception {
                identityProvider.discoveryNames("https://evil.example");

                expectProblem(mockMvc.perform(get("/auth/login")),
                        502, "The OIDC provider returned an unusable response");
            }
        }
    }

    @Nested
    @DisplayName("brings the user to")
    class PageAfterLogin {

        @Test
        @DisplayName("/ by default")
        void root() throws Exception {
            assertThat(pageAfterLogin(null)).isEqualTo("/");
            assertThat(pageAfterLogin("/")).isEqualTo("/");
        }

        @Test
        @DisplayName("no other page without an allow-list: 400")
        void nothingElse() throws Exception {
            expectPageRefused("/persons/1");
        }

        @Nested
        @TestPropertySource(properties = {
                "mfe-adapter.login.default-redirect-uri=https://mfe.example.com/home",
                "mfe-adapter.login.allowed-redirect-uris=/persons/**,https://mfe.example.com/persons/**"})
        @DisplayName("with an allow-list,")
        class AllowList {

            @Test
            @DisplayName("the configured default page when the login asks for none")
            void configuredDefault() throws Exception {
                assertThat(pageAfterLogin(null)).isEqualTo("https://mfe.example.com/home");
            }

            @ParameterizedTest
            @DisplayName("an allowed page, with its query")
            @ValueSource(strings = {
                    "/persons",
                    "/persons/1/edit?tab=names&sort=asc",
                    "https://mfe.example.com/persons/1",
                    "https://mfe.example.com:443/persons/1",
                    "https://mfe.example.com/home"})
            void allowed(String page) throws Exception {
                assertThat(pageAfterLogin(page)).isEqualTo(page);
            }

            @ParameterizedTest
            @DisplayName("no page that isn't allowed: 400")
            @ValueSource(strings = {
                    "/",
                    "/relationships",
                    "/personsandmore",
                    "persons/1",
                    "//evil.example/persons/1",
                    "///evil.example/persons/1",
                    "/\\evil.example/persons/1",
                    "/persons/..\\..\\admin",
                    "/persons/../admin",
                    "/persons/%2e%2e/admin",
                    "/persons/%252e%252e/admin",
                    "/persons/1\r\nSet-Cookie: a=b",
                    "https://evil.example/persons/1",
                    "http://mfe.example.com/persons/1",
                    "https://mfe.example.com:8443/persons/1",
                    "https://mfe.example.com.evil.example/persons/1",
                    "https://mfe.example.com@evil.example/persons/1",
                    "https://user@mfe.example.com/persons/1",
                    "https://mfe.example.com/persons/../admin",
                    "https:/persons/1",
                    "javascript:alert(1)"})
            void refused(String page) throws Exception {
                expectPageRefused(page);
            }
        }

        private String pageAfterLogin(String page) throws Exception {
            MockHttpServletResponse response = identityProvider.login(mockMvc, page);
            assertThat(response.getStatus()).isEqualTo(302);
            return response.getHeader(HttpHeaders.LOCATION);
        }

        private void expectPageRefused(String page) throws Exception {
            expectProblem(mockMvc.perform(get("/auth/login").queryParam("redirect_uri", page)),
                    400, "The redirect_uri is not allowed")
                    .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                    .andExpect(cookie().doesNotExist(TestSessions.COOKIE_NAME));
        }
    }

    private Start start() throws Exception {
        return StubIdentityProvider.start(mockMvc, null);
    }

    private ResultActions callback(Start start, String state) throws Exception {
        return mockMvc.perform(StubIdentityProvider.callback(start)
                .queryParam("code", "code").queryParam("state", state));
    }

    private static ResultActions expectProblem(ResultActions result, int status, String detail) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    private static String s256(String verifier) throws Exception {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
    }
}
