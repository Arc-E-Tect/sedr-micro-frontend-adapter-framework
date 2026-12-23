package com.arc_e_tect.mfa.referenceapp;

import com.arc_e_tect.mfa.framework.domain.model.InnerToken;
import com.arc_e_tect.mfa.framework.domain.model.ProxiedResponse;
import com.arc_e_tect.mfa.framework.domain.model.UserToken;
import com.arc_e_tect.mfa.framework.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.mfa.framework.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.SessionInnerToken;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.arc_e_tect.mfa.referenceapp.StubAuthorizationService.claims;
import static com.arc_e_tect.mfa.referenceapp.StubAuthorizationService.exchanged;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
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
 * The inner token in the running application: the MFA gets it with OAuth 2.0 Token
 * Exchange (RFC 8693), checks it, and reuses it until shortly before it expires.
 * The Authorization Service is a stub ({@link StubAuthorizationService}); the
 * microservice, which gets the inner token, is mocked.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=true",
        "mfe-adapter.security.token-exchange.enabled=true"})
@ActiveProfiles("test")
@DisplayName("The inner token")
class InnerTokenExchangeTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";
    private static final StubAuthorizationService authorizationService = new StubAuthorizationService();

    @DynamicPropertySource
    static void authorizationService(DynamicPropertyRegistry registry) {
        authorizationService.register(registry);
    }

    @AfterAll
    static void stopAuthorizationService() {
        authorizationService.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private MicroserviceClientPort microservice;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM SPRING_SESSION");
        mockMvc = TestSessions.mockMvc(context);
        authorizationService.reset();
        given(microservice.forward(any(), any())).willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Nested
    @DisplayName("is exchanged for the user token")
    class Exchange {

        @Test
        @DisplayName("with the request of RFC 8693, as the client that is registered for it")
        void requestOfTheStandard() throws Exception {
            String innerToken = innerToken(300);
            authorizationService.answers(exchanged(innerToken, 300));

            request(session()).andExpect(status().isOk());

            assertThat(tokensRelayed()).extracting(InnerToken::tokenValue).containsExactly(innerToken);
            LoggedRequest exchange = authorizationService.exchanges().getFirst();
            assertThat(StubIdentityProvider.form(exchange))
                    .containsEntry("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange")
                    .containsEntry("subject_token", "user-token")
                    .containsEntry("subject_token_type", "urn:ietf:params:oauth:token-type:access_token")
                    .containsEntry("audience", StubAuthorizationService.AUDIENCE)
                    .doesNotContainKey("scope");
            assertThat(exchange.getHeader("Authorization")).isEqualTo("Basic " + Base64.getEncoder().encodeToString(
                    (StubAuthorizationService.CLIENT_ID + ":" + StubAuthorizationService.CLIENT_SECRET).getBytes()));
        }

        @Nested
        @TestPropertySource(properties = {
                "mfe-adapter.authorization-service.audience=family-ties",
                "spring.security.oauth2.client.registration.authorization-service.scope=persons"})
        @DisplayName("for a microservice and a scope")
        class ForAMicroservice {

            @Test
            @DisplayName("that the MFA's configuration names")
            void audienceAndScope() throws Exception {
                authorizationService.answers(exchanged(innerToken(300), 300));

                request(session()).andExpect(status().isOk());

                assertThat(StubIdentityProvider.form(authorizationService.exchanges().getFirst()))
                        .containsEntry("audience", "family-ties")
                        .containsEntry("scope", "persons");
            }
        }

        @Test
        @DisplayName("and gives the MFA the claims that it holds, such as the user's roles")
        void claimsAreInTheToken() throws Exception {
            authorizationService.answers(exchanged(innerToken(300), 300));

            request(session()).andExpect(status().isOk());

            InnerToken token = tokensRelayed().getFirst();
            assertThat(token.getClaim("roles")).isEqualTo(List.of("USER", "READ_WRITE"));
            assertThat(token.getClaim("sub")).isEqualTo("jdoe");
        }

        @Test
        @DisplayName("also when it has no roles: the microservice decides what that means")
        void withoutRoles() throws Exception {
            String innerToken = authorizationService.signed(claims(300).claim("roles", null).build());
            authorizationService.answers(exchanged(innerToken, 300));

            request(session()).andExpect(status().isOk());

            assertThat(tokensRelayed().getFirst().tokenValue()).isEqualTo(innerToken);
            assertThat(tokensRelayed().getFirst().getClaim("roles")).isNull();
        }

        @Test
        @DisplayName("and has the type of an access token (RFC 9068)")
        void accessToken() throws Exception {
            authorizationService.answers(exchanged(authorizationService.signed(claims(300).build(), "at+jwt"), 300));

            request(session()).andExpect(status().isOk());
        }

        @Nested
        @TestPropertySource(properties = "mfe-adapter.authorization-service.token-types=JWT")
        @DisplayName("with the token types that the MFA's configuration names (#174)")
        class ConfiguredTypes {

            @Test
            @DisplayName("such as JWT, as some Authorization Services type their access tokens")
            void plainJwt() throws Exception {
                authorizationService.answers(exchanged(authorizationService.signed(claims(300).build(), "JWT"), 300));

                request(session()).andExpect(status().isOk());
            }
        }

        @Test
        @DisplayName("and can be signed with an elliptic-curve key")
        void ellipticCurve() throws Exception {
            authorizationService.answers(exchanged(
                    authorizationService.signedWithEllipticCurve(claims(300).build()), 300));

            request(session()).andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("is reused")
    class Reused {

        @Test
        @DisplayName("by the next request in the session, with all its claims")
        void nextRequest() throws Exception {
            String innerToken = authorizationService.signed(claims(300)
                    .claim("department", Map.of("name", "Registry", "floors", List.of(1, 2))).build());
            authorizationService.answers(exchanged(innerToken, 300));
            Cookie session = session();

            request(session).andExpect(status().isOk());
            request(session).andExpect(status().isOk());

            assertThat(authorizationService.exchanges()).hasSize(1);
            InnerToken reused = tokensRelayed().getLast();
            assertThat(reused).isEqualTo(tokensRelayed().getFirst());
            assertThat(reused.getClaim("department"))
                    .isEqualTo(Map.of("name", "Registry", "floors", List.of(1L, 2L)));
        }

        @ParameterizedTest
        @CsvSource(nullValues = "-", value = {
                "50, 50", "50, 300", "300, 50", "50, -", "-, 50", "-, -"})
        @DisplayName("not in the last minute before it expires, nor when nobody says when it expires")
        void shortlyBeforeItExpires(Integer inTheToken, Integer inTheAnswer) throws Exception {
            authorizationService.answers(exchanged(innerToken(inTheToken), inTheAnswer));
            Cookie session = session();

            request(session).andExpect(status().isOk());
            request(session).andExpect(status().isOk());

            assertThat(authorizationService.exchanges()).hasSize(2);
        }

        @ParameterizedTest
        @CsvSource(nullValues = "-", value = {"300, -", "-, 300"})
        @DisplayName("when only the token or only the answer says when it expires")
        void oneExpiry(Integer inTheToken, Integer inTheAnswer) throws Exception {
            authorizationService.answers(exchanged(innerToken(inTheToken), inTheAnswer));
            Cookie session = session();

            request(session).andExpect(status().isOk());
            request(session).andExpect(status().isOk());

            assertThat(authorizationService.exchanges()).hasSize(1);
        }

        @Test
        @DisplayName("by nobody else: another session gets a token of its own")
        void otherSession() throws Exception {
            authorizationService.answers(exchanged(innerToken(300), 300));

            request(session()).andExpect(status().isOk());
            request(session()).andExpect(status().isOk());

            assertThat(authorizationService.exchanges()).hasSize(2);
        }

        @Test
        @DisplayName("by requests that arrive together: they share one exchange")
        void parallelRequests() throws Exception {
            authorizationService.answers(exchanged(innerToken(300), 300).withFixedDelay(500));
            Cookie session = session();
            Callable<Integer> request = () -> request(session).andReturn().getResponse().getStatus();

            try (ExecutorService browser = Executors.newFixedThreadPool(4)) {
                for (Future<Integer> answer : browser.invokeAll(List.of(request, request, request, request))) {
                    assertThat(answer.get()).isEqualTo(200);
                }
            }

            assertThat(authorizationService.exchanges()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("in a session that replicas of the MFA share")
    class SharedSession {

        @Autowired
        private SessionRepository<?> sessions;

        @Test
        @DisplayName("can be exchanged by two replicas at the same moment")
        void sameMoment() throws Exception {
            String sessionId = id(session());
            CyclicBarrier sameMoment = new CyclicBarrier(2);
            InnerTokenServicePort exchange = userToken -> {
                await(sameMoment);
                return token("inner-token");
            };
            Callable<InnerToken> replica = () -> inSession(sessionId, exchange);

            try (ExecutorService replicas = Executors.newFixedThreadPool(2)) {
                for (Future<InnerToken> answer : replicas.invokeAll(List.of(replica, replica))) {
                    assertThat(answer.get().tokenValue()).isEqualTo("inner-token");
                }
            }

            assertThat(inSession(sessionId, never()).tokenValue()).isEqualTo("inner-token");
        }

        @Test
        @DisplayName("doesn't bring the session back when the user logs out during the exchange")
        void loggedOutMeanwhile() throws Exception {
            String sessionId = id(session());

            inSession(sessionId, userToken -> {
                sessions.deleteById(sessionId);
                return token("inner-token");
            });

            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class)).isZero();
        }

        // Every call is another replica, which shares nothing but the session store
        private InnerToken inSession(String sessionId, InnerTokenServicePort exchange) {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setSession(new MockHttpSession(null, sessionId));
            return new SessionInnerToken(sessions, request).of(userToken(), exchange);
        }

        private static InnerTokenServicePort never() {
            return userToken -> {
                throw new AssertionError("no exchange expected");
            };
        }

        private static InnerToken token(String value) {
            return new InnerToken(value, Map.of(), Instant.now().plusSeconds(300));
        }

        private static void await(CyclicBarrier barrier) {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        // The cookie holds the session's id in Base64
        private static String id(Cookie session) {
            return new String(Base64.getDecoder().decode(session.getValue()));
        }
    }

    @Nested
    @DisplayName("never reaches the microservice")
    class Refused {

        private static final String UNUSABLE = "The authorization service returned an unusable response";
        private static final String UNAVAILABLE = "The authorization service is unavailable";

        @Test
        @DisplayName("when the Authorization Service can't be reached: 503")
        void unreachable() throws Exception {
            expectRefused(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER), 503, UNAVAILABLE);
        }

        @Test
        @DisplayName("when the keys to check it can't be reached: 503")
        void keysUnreachable() throws Exception {
            String innerToken = StubAuthorizationService.signedWithNewKey(claims(300).build());
            authorizationService.keysAnswer(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

            expectRefused(exchanged(innerToken, 300), 503, UNAVAILABLE);
        }

        @Test
        @DisplayName("when the Authorization Service refuses the exchange or fails: 502")
        void errors() throws Exception {
            expectRefused(jsonResponse("{\"error\":\"invalid_request\"}", 400), 502, UNUSABLE);
            expectRefused(jsonResponse("{\"error\":\"invalid_client\"}", 401), 502, UNUSABLE);
            expectRefused(aResponse().withStatus(500), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when the answer has no token: 502")
        void noToken() throws Exception {
            expectRefused(okJson("{}"), 502, UNUSABLE);
            expectRefused(aResponse().withStatus(200).withBody("<html>"), 502, UNUSABLE);
            expectRefused(aResponse().withStatus(200), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when it isn't a JWT, so the MFA can't check it: 502")
        void notAJwt() throws Exception {
            expectRefused(exchanged("inner-token-abc123", 300), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when it is signed with a key that isn't the Authorization Service's: 502")
        void wrongSignature() throws Exception {
            expectRefused(exchanged(authorizationService.signedByAnother(claims(300).build()), 300), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when the key to check it is unknown, or the Authorization Service doesn't hand out its keys: 502")
        void noKey() throws Exception {
            String innerToken = StubAuthorizationService.signedWithNewKey(claims(300).build());
            expectRefused(exchanged(innerToken, 300), 502, UNUSABLE);

            authorizationService.keysAnswer(aResponse().withStatus(500));
            expectRefused(exchanged(innerToken, 300), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when it has another type than that of an access token, or none: 502 (#174)")
        void otherType() throws Exception {
            expectRefused(exchanged(authorizationService.signed(claims(300).build(), "JWT"), 300), 502, UNUSABLE);
            expectRefused(exchanged(authorizationService.signed(claims(300).build(), "id+jwt"), 300), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when it is from another issuer, or names none: 502 (#174)")
        void otherIssuer() throws Exception {
            expectRefused(exchanged(innerToken(claims(300).issuer("https://other.example.com")), 300), 502, UNUSABLE);
            expectRefused(exchanged(innerToken(claims(300).issuer(null)), 300), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when it is for another service, or names none: 502 (#174)")
        void otherAudience() throws Exception {
            expectRefused(exchanged(innerToken(claims(300).audience("other-service")), 300), 502, UNUSABLE);
            expectRefused(exchanged(innerToken(claims(300).audience((String) null)), 300), 502, UNUSABLE);
        }

        @Test
        @DisplayName("when it has expired: 502")
        void expired() throws Exception {
            expectRefused(exchanged(innerToken(-120), 300), 502, UNUSABLE);
        }

        private void expectRefused(ResponseDefinitionBuilder answer, int status, String detail) throws Exception {
            authorizationService.answers(answer);
            Cookie session = session();

            expectProblem(request(session), status, detail);
            then(microservice).shouldHaveNoInteractions();

            // The session is fine, so the request succeeds as soon as the service does
            mockMvc.perform(get("/auth/session").cookie(session)).andExpect(status().isOk());
        }
    }

    private String innerToken(Integer expiresIn) {
        return authorizationService.signed(claims(expiresIn).build());
    }

    private String innerToken(com.nimbusds.jwt.JWTClaimsSet.Builder claims) {
        return authorizationService.signed(claims.build());
    }

    private static UserToken userToken() {
        return new UserToken("user-token", Instant.now().plusSeconds(600), "jdoe");
    }

    private Cookie session() throws Exception {
        return TestSessions.startSession(context, userToken());
    }

    private ResultActions request(Cookie session) throws Exception {
        return mockMvc.perform(get(PATH).cookie(session));
    }

    private static void expectProblem(ResultActions result, int status, String detail) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    // The inner tokens that went to the microservice
    private List<InnerToken> tokensRelayed() {
        ArgumentCaptor<InnerToken> tokens = ArgumentCaptor.captor();
        then(microservice).should(atLeastOnce()).forward(any(), tokens.capture());
        return tokens.getAllValues();
    }
}
