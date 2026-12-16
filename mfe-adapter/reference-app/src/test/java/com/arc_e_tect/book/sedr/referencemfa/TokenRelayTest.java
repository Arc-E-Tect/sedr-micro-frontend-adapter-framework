package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The token-relay switch in the running application: the inner token obtained by
 * the token exchange reaches the microservice (WireMock) only when token relay is on.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=true",
        "mfe-adapter.security.token-exchange.enabled=true"
})
@ActiveProfiles("test")
@DisplayName("Token relay to the microservice")
class TokenRelayTest {

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());
    private static final String PATH = "/v1/familyties/lastnames/Smith";

    @DynamicPropertySource
    static void microserviceBaseUrl(DynamicPropertyRegistry registry) {
        // Started here, because the application context reads the base URL before any test method runs;
        // each nested class has an application context of its own
        if (!microservice.isRunning()) {
            microservice.start();
        }
        registry.add("mfe-adapter.microservice.base-url", microservice::baseUrl);
    }

    @AfterAll
    static void stopMicroservice() {
        microservice.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private InnerTokenServicePort innerTokenService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        microservice.resetAll();
        microservice.stubFor(get(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200)));
        mockMvc = TestSessions.mockMvc(context);
        given(innerTokenService.swapForInnerToken(any()))
                .willReturn(new InnerToken("inner-token", Map.of(), Instant.now().plusSeconds(600)));
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.security.token-relay.enabled=true")
    @DisplayName("when token relay is on")
    class On {

        @Test
        @DisplayName("the microservice receives the inner token as a Bearer token")
        void innerTokenIsRelayed() throws Exception {
            mockMvc.perform(MockMvcRequestBuilders.get(PATH).cookie(TestSessions.startSession(context)))
                    .andExpect(status().isOk());

            microservice.verify(getRequestedFor(urlEqualTo(PATH))
                    .withHeader("Authorization", equalTo("Bearer inner-token")));
        }
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.security.token-relay.enabled=false")
    @DisplayName("when token relay is off")
    class Off {

        @Test
        @DisplayName("the microservice receives no Authorization header")
        void nothingIsRelayed() throws Exception {
            mockMvc.perform(MockMvcRequestBuilders.get(PATH).cookie(TestSessions.startSession(context)))
                    .andExpect(status().isOk());

            microservice.verify(getRequestedFor(urlEqualTo(PATH))
                    .withHeader("Authorization", absent()));
        }
    }
}
