package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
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

import java.time.Instant;
import java.util.List;

import static com.arc_e_tect.book.sedr.referencemfa.StubIdentityProvider.refreshedTokens;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An MFA without an Authorization Service in the running application: the user token holds
 * all the roles, and reaches the microservice itself.
 * The identity provider ({@link StubIdentityProvider}) and the microservice are stubs;
 * nothing in the MFA is mocked.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.token=user"
})
@ActiveProfiles("test")
@DisplayName("Relay of the user token to the microservice")
class UserTokenRelayTest {

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());
    private static final StubIdentityProvider identityProvider = new StubIdentityProvider();
    private static final String PATH = "/v1/familyties/lastnames/Smith";

    @DynamicPropertySource
    static void stubs(DynamicPropertyRegistry registry) {
        if (!microservice.isRunning()) {
            microservice.start();
        }
        registry.add("mfe-adapter.microservice.base-url", microservice::baseUrl);
        identityProvider.register(registry);
    }

    @AfterAll
    static void stopStubs() {
        microservice.stop();
        identityProvider.stop();
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        microservice.resetAll();
        microservice.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlEqualTo(PATH))
                .willReturn(aResponse().withStatus(200)));
        identityProvider.reset();
        mockMvc = TestSessions.mockMvc(context);
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.security.token-relay.enabled=true")
    @DisplayName("when token relay is on")
    class On {

        @Test
        @DisplayName("the microservice receives the user token of the login as a Bearer token")
        void userTokenIsRelayed() throws Exception {
            Cookie session = identityProvider.login(mockMvc, null).getCookie(TestSessions.COOKIE_NAME);

            request(session).andExpect(status().isOk());

            assertThat(authorizationHeaders()).containsExactly("Bearer " + StubIdentityProvider.ACCESS_TOKEN);
        }

        @Test
        @DisplayName("the refresh token stays in the MFA")
        void refreshTokenIsNotRelayed() throws Exception {
            request(sessionWithToken(600, "a-refresh-token")).andExpect(status().isOk());

            assertThat(microserviceRequests()).singleElement()
                    .satisfies(request -> assertThat(request.getHeaders().toString()).doesNotContain("a-refresh-token"));
        }

        @Test
        @DisplayName("an expired user token is refreshed first")
        void expiredTokenIsRefreshed() throws Exception {
            identityProvider.refreshAnswers(refreshedTokens("a-new-token", 600, null));

            request(sessionWithToken(-1, "a-refresh-token")).andExpect(status().isOk());

            assertThat(authorizationHeaders()).containsExactly("Bearer a-new-token");
        }

        @Test
        @DisplayName("an expired user token that can't be refreshed ends the session, and nothing is forwarded")
        void expiredTokenEndsTheSession() throws Exception {
            Cookie session = sessionWithToken(-1, null);

            request(session).andExpect(status().isUnauthorized())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("A valid session is required"));

            assertThat(microserviceRequests()).isEmpty();
            mockMvc.perform(get("/auth/session").cookie(session)).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.security.token-relay.enabled=false")
    @DisplayName("when token relay is off")
    class Off {

        @Test
        @DisplayName("the microservice receives no Authorization header, and the token's expiry doesn't matter")
        void nothingIsRelayed() throws Exception {
            request(sessionWithToken(-1, "a-refresh-token")).andExpect(status().isOk());

            assertThat(microserviceRequests()).singleElement()
                    .satisfies(request -> assertThat(request.containsHeader("Authorization")).isFalse());
            assertThat(identityProvider.refreshRequests()).isEmpty();
        }
    }

    private Cookie sessionWithToken(long expiresInSeconds, String refreshToken) throws Exception {
        return TestSessions.startSession(context,
                new UserToken("the-token", Instant.now().plusSeconds(expiresInSeconds), "jdoe", refreshToken));
    }

    private ResultActions request(Cookie session) throws Exception {
        return mockMvc.perform(get(PATH).cookie(session));
    }

    private static List<LoggedRequest> microserviceRequests() {
        return microservice.findAll(getRequestedFor(anyUrl()));
    }

    private static List<String> authorizationHeaders() {
        return microserviceRequests().stream().map(request -> request.getHeader("Authorization")).toList();
    }
}
