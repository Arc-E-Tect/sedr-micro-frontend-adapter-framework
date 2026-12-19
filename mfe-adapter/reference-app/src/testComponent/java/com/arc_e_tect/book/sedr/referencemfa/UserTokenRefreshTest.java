package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.arc_e_tect.book.sedr.referencemfa.StubIdentityProvider.refreshedTokens;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.atLeastOnce;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The lifetime of the user token in the running application: no expired token leaves the
 * MFA. The identity provider is a stub ({@link StubIdentityProvider}); the Authorization
 * Service, which gets the user token, and the microservice are mocked.
 */
@SpringBootTest(properties = "mfe-adapter.security.token-exchange.enabled=true")
@ActiveProfiles("test")
@DisplayName("The user token")
class UserTokenRefreshTest {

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

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private InnerTokenServicePort authorizationService;

    @MockitoBean
    private MicroserviceClientPort microservice;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM SPRING_SESSION");
        mockMvc = TestSessions.mockMvc(context);
        identityProvider.reset();
        // Too short to be reused, so every request shows which user token the MFA sends
        given(authorizationService.swapForInnerToken(any()))
                .willReturn(new InnerToken("inner-token", Map.of(), Instant.now().plusSeconds(30)));
        given(microservice.forward(any(), any())).willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Nested
    @DisplayName("is refreshed")
    class Refreshed {

        @Test
        @DisplayName("with the refresh token of the login, as the client that the user logged in with")
        void withRefreshTokenOfLogin() throws Exception {
            identityProvider.loginGrants(30L, "a-refresh-token");
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null));
            Cookie session = identityProvider.login(mockMvc, null).getCookie(TestSessions.COOKIE_NAME);

            request(session).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly("a-new-token");
            LoggedRequest refresh = identityProvider.refreshRequests().getFirst();
            assertThat(StubIdentityProvider.form(refresh)).containsEntry("refresh_token", "a-refresh-token");
            assertThat(refresh.getHeader("Authorization")).startsWith("Basic ");
        }

        @Test
        @DisplayName("once: the next request finds the new token in the session")
        void newTokenIsKept() throws Exception {
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null));
            Cookie session = sessionWithToken(-1, "a-refresh-token");

            request(session).andExpect(status().isOk());
            request(session).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly("a-new-token", "a-new-token");
            assertThat(identityProvider.refreshRequests()).hasSize(1);
        }

        @Test
        @DisplayName("within the last minute before it expires, so it doesn't expire on its way")
        void shortlyBeforeItExpires() throws Exception {
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null));

            request(sessionWithToken(50, "a-refresh-token")).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly("a-new-token");
        }

        @Test
        @DisplayName("with the newest refresh token, when the provider replaces it at every refresh")
        void rotatedRefreshToken() throws Exception {
            Cookie session = sessionWithToken(-1, "refresh-1");

            identityProvider.refreshAnswers(refreshedTokens("token-2", 30, "refresh-2"));
            request(session).andExpect(status().isOk());
            identityProvider.refreshAnswers(refreshedTokens("token-3", 30, null));
            request(session).andExpect(status().isOk());
            request(session).andExpect(status().isOk());

            assertThat(identityProvider.refreshRequests().stream().map(StubIdentityProvider::form))
                    .extracting(form -> form.get("refresh_token"))
                    .containsExactly("refresh-1", "refresh-2", "refresh-2");
        }

        @Test
        @DisplayName("once for requests that arrive together: a provider may accept a refresh token only once")
        void parallelRequests() throws Exception {
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, "refresh-2").withFixedDelay(500));
            Cookie session = sessionWithToken(-1, "refresh-1");
            Callable<Integer> request = () -> request(session).andReturn().getResponse().getStatus();

            try (ExecutorService browser = Executors.newFixedThreadPool(4)) {
                List<Future<Integer>> answers = browser.invokeAll(List.of(request, request, request, request));
                for (Future<Integer> answer : answers) {
                    assertThat(answer.get()).isEqualTo(200);
                }
            }

            assertThat(identityProvider.refreshRequests()).hasSize(1);
            assertThat(tokensUsed()).hasSize(4).containsOnly("a-new-token");
        }
    }

    @Nested
    @DisplayName("is used as it is")
    class NotRefreshed {

        @Test
        @DisplayName("while it is valid")
        void whileValid() throws Exception {
            request(sessionWithToken(300, "a-refresh-token")).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly("the-token");
            assertThat(identityProvider.refreshRequests()).isEmpty();
        }

        @Test
        @DisplayName("until it really expires, without a refresh token")
        void withoutRefreshToken() throws Exception {
            request(sessionWithToken(30, null)).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly("the-token");
        }

        @Test
        @DisplayName("until it really expires, while the provider can't refresh it")
        void providerFailsBeforeExpiry() throws Exception {
            identityProvider.refreshAnswers(aResponse().withStatus(503));

            request(sessionWithToken(30, "a-refresh-token")).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly("the-token");
        }

        @Test
        @DisplayName("as long as the session lives, when the provider doesn't say when it expires")
        void unknownExpiry() throws Exception {
            identityProvider.loginGrants(null, "a-refresh-token");
            Cookie session = identityProvider.login(mockMvc, null).getCookie(TestSessions.COOKIE_NAME);

            request(session).andExpect(status().isOk());

            assertThat(tokensUsed()).containsExactly(StubIdentityProvider.ACCESS_TOKEN);
            assertThat(identityProvider.refreshRequests()).isEmpty();
        }
    }

    @Nested
    @DisplayName("ends the session when it has expired and")
    class EndsTheSession {

        @Test
        @DisplayName("there is no refresh token")
        void withoutRefreshToken() throws Exception {
            expectSessionEnded(sessionWithToken(-1, null));
        }

        @Test
        @DisplayName("the provider no longer accepts the refresh token")
        void refreshTokenIsRefused() throws Exception {
            identityProvider.refreshAnswers(jsonResponse("{\"error\":\"invalid_grant\"}", 400));

            expectSessionEnded(sessionWithToken(-1, "a-refresh-token"));
        }

        private void expectSessionEnded(Cookie session) throws Exception {
            expectProblem(request(session), 401, "A valid session is required");

            then(authorizationService).shouldHaveNoInteractions();
            then(microservice).shouldHaveNoInteractions();
            assertThat(storedSessions()).isZero();
            mockMvc.perform(get("/auth/session").cookie(session)).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("leaves the session alone when it has expired and the provider")
    class KeepsTheSession {

        @Test
        @DisplayName("can't be reached: 503, and a later request succeeds")
        void providerIsUnreachable() throws Exception {
            identityProvider.refreshAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
            Cookie session = sessionWithToken(-1, "a-refresh-token");

            expectProblem(request(session), 503, "The OIDC provider is unavailable");
            then(authorizationService).shouldHaveNoInteractions();

            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null));
            request(session).andExpect(status().isOk());
        }

        @Test
        @DisplayName("answers with an error of its own: 502")
        void providerAnswersWithError() throws Exception {
            identityProvider.refreshAnswers(aResponse().withStatus(500));

            expectProblem(request(sessionWithToken(-1, "a-refresh-token")),
                    502, "The OIDC provider returned an unusable response");

            assertThat(storedSessions()).isEqualTo(1);
        }

        @Test
        @DisplayName("refuses the MFA as a client: 502, because logging in again wouldn't help")
        void clientIsRefused() throws Exception {
            identityProvider.refreshAnswers(jsonResponse("{\"error\":\"invalid_client\"}", 401));

            expectProblem(request(sessionWithToken(-1, "a-refresh-token")),
                    502, "The OIDC provider returned an unusable response");

            assertThat(storedSessions()).isEqualTo(1);
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.token-exchange.enabled=false",
            "mfe-adapter.security.token-relay.enabled=false"})
    @DisplayName("doesn't matter when the MFA sends it to nobody:")
    class NotUsed {

        @Test
        @DisplayName("with token exchange off, an expired token is neither refreshed nor ends the session")
        void expiredToken_isIgnored() throws Exception {
            request(sessionWithToken(-1, "a-refresh-token")).andExpect(status().isOk());

            assertThat(identityProvider.refreshRequests()).isEmpty();
            assertThat(storedSessions()).isEqualTo(1);
        }
    }

    private Cookie sessionWithToken(long expiresInSeconds, String refreshToken) throws Exception {
        return TestSessions.startSession(context,
                new UserToken("the-token", Instant.now().plusSeconds(expiresInSeconds), "jdoe", refreshToken));
    }

    private ResultActions request(Cookie session) throws Exception {
        return mockMvc.perform(get(PATH).cookie(session));
    }

    private static void expectProblem(ResultActions result, int status, String detail) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    // The user tokens that the Authorization Service got
    private List<String> tokensUsed() {
        ArgumentCaptor<UserToken> tokens = ArgumentCaptor.captor();
        then(authorizationService).should(atLeastOnce()).swapForInnerToken(tokens.capture());
        return tokens.getAllValues().stream().map(UserToken::tokenValue).toList();
    }

    private Integer storedSessions() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
    }
}
