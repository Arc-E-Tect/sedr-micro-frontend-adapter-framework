package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.referencemfa.StubIdentityProvider.Start;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import io.netty.channel.ChannelOption;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.time.Instant;

import static com.arc_e_tect.book.sedr.referencemfa.StubAuthorizationService.claims;
import static com.arc_e_tect.book.sedr.referencemfa.StubAuthorizationService.exchanged;
import static com.arc_e_tect.book.sedr.referencemfa.StubIdentityProvider.refreshedTokens;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.util.ReflectionTestUtils.getField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The timeouts of the calls that the MFA makes, in the running application: a service that
 * doesn't respond in time gives {@code 504}, and doesn't hold the MFA's threads.
 * The microservice, the Authorization Service and the OIDC Provider are stubs.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("A service that the MFA calls")
class OutboundTimeoutTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";
    private static final String TOO_LATE = "The %s did not respond in time";
    // Longer than the timeouts in these tests, and shorter than the default one
    private static final int SLOW = 3_000;

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());
    private static final StubAuthorizationService authorizationService = new StubAuthorizationService();
    private static final StubIdentityProvider identityProvider = new StubIdentityProvider();

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        if (!microservice.isRunning()) {
            microservice.start();
        }
        registry.add("mfe-adapter.microservice.base-url", microservice::baseUrl);
        authorizationService.register(registry);
        identityProvider.register(registry);
    }

    @AfterAll
    static void stopServices() {
        microservice.stop();
        authorizationService.stop();
        identityProvider.stop();
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void everythingWorks() {
        microservice.resetAll();
        microserviceAnswers(okJson("[]"));
        identityProvider.reset();
        authorizationService.reset();
        authorizationService.answers(exchanged(authorizationService.signed(claims(300).build()), 300));
        mockMvc = TestSessions.mockMvc(context);
    }

    @Nested
    @TestPropertySource(properties = "spring.http.clients.read-timeout=500ms")
    @DisplayName("has as long as spring.http.clients.read-timeout says:")
    class ReadTimeout {

        @Test
        @DisplayName("504 when the microservice doesn't answer")
        void microservice() throws Exception {
            microserviceAnswers(okJson("[]").withFixedDelay(SLOW));

            expectTooLate(request(session()), "microservice");
        }

        @Test
        @DisplayName("504 when the microservice stops halfway through its answer")
        void microserviceStopsHalfway() throws Exception {
            microserviceAnswers(okJson("[\"" + "x".repeat(1_000) + "\"]").withChunkedDribbleDelay(2, 2 * SLOW));

            expectTooLate(request(session()), "microservice");
        }

        @Test
        @DisplayName("504 when the Authorization Service doesn't answer the token exchange")
        void tokenExchange() throws Exception {
            authorizationService.answers(
                    exchanged(authorizationService.signed(claims(300).build()), 300).withFixedDelay(SLOW));

            expectTooLate(request(session()), "authorization service");
        }

        @Test
        @DisplayName("504 when the Authorization Service doesn't give the keys that check the inner token")
        void keysOfAuthorizationService() throws Exception {
            authorizationService.answers(
                    exchanged(StubAuthorizationService.signedWithNewKey(claims(300).build()), 300));
            authorizationService.keysAnswer(okJson("{\"keys\":[]}").withFixedDelay(SLOW));

            expectTooLate(request(session()), "authorization service");
        }

        @Test
        @DisplayName("504 when the OIDC Provider doesn't refresh the user token, and a later request succeeds")
        void refresh() throws Exception {
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null).withFixedDelay(SLOW));
            Cookie session = TestSessions.startSession(context,
                    new UserToken("the-token", Instant.now().minusSeconds(1), "jdoe", "a-refresh-token"));

            expectTooLate(request(session), "OIDC provider");

            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null));
            request(session).andExpect(status().isOk());
        }

        @Test
        @DisplayName("504 when the OIDC Provider doesn't exchange the code of a login")
        void codeExchange() throws Exception {
            Start start = StubIdentityProvider.start(mockMvc, null);
            identityProvider.tokenEndpointAnswers(okJson("{}").withFixedDelay(SLOW));

            expectTooLate(callback(start), "OIDC provider");
        }

        @Test
        @DisplayName("504 when the OIDC Provider doesn't give the user info at a login")
        void userInfo() throws Exception {
            Start start = StubIdentityProvider.start(mockMvc, null);
            identityProvider.grantsTokens(start.nonce());
            identityProvider.userInfoAnswers(okJson("{\"sub\":\"jdoe\"}").withFixedDelay(SLOW));

            expectTooLate(callback(start), "OIDC provider");
        }

        @Test
        @DisplayName("a logout doesn't wait longer for the OIDC Provider either, and still succeeds")
        void revocation() throws Exception {
            Cookie session = session();
            identityProvider.revocationAnswers(okJson("{}").withFixedDelay(SLOW));

            Instant start = Instant.now();
            mockMvc.perform(post("/auth/logout").cookie(session).with(TestSessions.csrfToken()))
                    .andExpect(status().isNoContent());

            assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofMillis(SLOW));
            assertThat(identityProvider.revocationRequests()).hasSize(1);
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "spring.http.clients.read-timeout=500ms",
            "spring.http.serviceclient.microservice.read-timeout=20s",
            "spring.http.serviceclient.authorization-service.read-timeout=20s",
            "spring.http.serviceclient.oidc-provider.read-timeout=20s"})
    @DisplayName("has as long as its own timeout says, under spring.http.serviceclient:")
    class OwnReadTimeout {

        @Test
        @DisplayName("slow answers at the login, the refresh, the token exchange and the microservice all arrive")
        void everyClientHasItsOwn() throws Exception {
            identityProvider.loginGrants(30L, "a-refresh-token");
            Start start = StubIdentityProvider.start(mockMvc, null);
            identityProvider.grantsTokens(start.nonce());
            identityProvider.userInfoAnswers(okJson("{\"sub\":\"jdoe\"}").withFixedDelay(1_000));
            Cookie session = callback(start).andExpect(status().isFound())
                    .andReturn().getResponse().getCookie(TestSessions.COOKIE_NAME);
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null).withFixedDelay(1_000));
            authorizationService.answers(
                    exchanged(authorizationService.signed(claims(300).build()), 300).withFixedDelay(1_000));
            microserviceAnswers(okJson("[]").withFixedDelay(1_000));

            request(session).andExpect(status().isOk());
            assertThat(identityProvider.refreshRequests()).hasSize(1);
        }
    }

    @Nested
    @TestPropertySource(properties = "spring.http.serviceclient.microservice.read-timeout=500ms")
    @DisplayName("can have a shorter timeout than the others:")
    class ShorterForOne {

        @Test
        @DisplayName("504 for the slow microservice, while the Authorization Service may be as slow")
        void onlyTheMicroservice() throws Exception {
            authorizationService.answers(
                    exchanged(authorizationService.signed(claims(300).build()), 300).withFixedDelay(1_000));
            microserviceAnswers(okJson("[]").withFixedDelay(SLOW));

            expectTooLate(request(session()), "microservice");
            assertThat(authorizationService.exchanges()).hasSize(1);
        }
    }

    // Spring Security reads this timeout from a system property when it makes the decoder of the
    // ID token, at the first login, so this test needs an application of its own
    @Nested
    @TestPropertySource(properties = "spring.application.name=slow-signing-keys")
    @DisplayName("gives 504 too when Spring Security's own timeout applies:")
    class SpringSecuritysTimeout {

        private static final String TIMEOUT = "sun.net.client.defaultReadTimeout";

        @AfterEach
        void restoreTimeout() {
            System.clearProperty(TIMEOUT);
        }

        @Test
        @DisplayName("the OIDC Provider doesn't give the keys that check the ID token")
        void keysOfIdentityProvider() throws Exception {
            System.setProperty(TIMEOUT, "500");
            Start start = StubIdentityProvider.start(mockMvc, null);
            identityProvider.grantsTokens(start.nonce());
            identityProvider.keysAnswer(okJson("{\"keys\":[]}").withFixedDelay(SLOW));

            expectTooLate(callback(start), "OIDC provider");
        }
    }

    @Nested
    @DisplayName("without configured timeouts")
    class Defaults {

        @ParameterizedTest
        @ValueSource(strings = {"microservice", "authorizationService", "oidcProvider"})
        @DisplayName("has 2 seconds to accept a connection and 10 seconds to answer")
        void defaults(String service) {
            assertThat(connectTimeout(service)).isEqualTo(Duration.ofSeconds(2));
            assertThat(httpClient(service).configuration().responseTimeout()).isEqualTo(Duration.ofSeconds(10));
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "spring.http.clients.connect-timeout=1s",
            "spring.http.serviceclient.microservice.connect-timeout=3s"})
    @DisplayName("has as long to accept a connection as")
    class ConnectTimeout {

        @Test
        @DisplayName("spring.http.clients.connect-timeout says, or its own timeout under spring.http.serviceclient")
        void configured() {
            assertThat(connectTimeout("microservice")).isEqualTo(Duration.ofSeconds(3));
            assertThat(connectTimeout("authorizationService")).isEqualTo(Duration.ofSeconds(1));
            assertThat(connectTimeout("oidcProvider")).isEqualTo(Duration.ofSeconds(1));
        }
    }

    private Duration connectTimeout(String service) {
        Object millis = httpClient(service).configuration().options().get(ChannelOption.CONNECT_TIMEOUT_MILLIS);
        return millis == null ? null : Duration.ofMillis((Integer) millis);
    }

    // A connection that is neither accepted nor refused can't be made on every network, so these
    // tests look at the settings of the client instead
    private HttpClient httpClient(String service) {
        WebClient client = context.getBean(service + "WebClient", WebClient.class);
        Object connector = getField(getField(client, "exchangeFunction"), "connector");
        return (HttpClient) getField(connector, "httpClient");
    }

    private static void microserviceAnswers(ResponseDefinitionBuilder answer) {
        microservice.stubFor(any(anyUrl()).willReturn(answer));
    }

    private Cookie session() throws Exception {
        return TestSessions.startSession(context);
    }

    private ResultActions request(Cookie session) throws Exception {
        return mockMvc.perform(get(PATH).cookie(session));
    }

    private ResultActions callback(Start start) throws Exception {
        return mockMvc.perform(StubIdentityProvider.callback(start)
                .queryParam("code", "code").queryParam("state", start.state()));
    }

    private static void expectTooLate(ResultActions result, String service) throws Exception {
        result.andExpect(status().isGatewayTimeout())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Gateway Timeout"))
                .andExpect(jsonPath("$.status").value(504))
                .andExpect(jsonPath("$.detail").value(TOO_LATE.formatted(service)));
    }
}
