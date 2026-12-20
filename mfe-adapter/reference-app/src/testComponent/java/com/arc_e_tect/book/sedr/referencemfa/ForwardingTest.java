package com.arc_e_tect.book.sedr.referencemfa;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * How the running application forwards a request to the microservice (WireMock): to which
 * address, and with which headers.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@ActiveProfiles("test")
@DisplayName("Forwarding a request to the microservice")
class ForwardingTest {

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());
    private static final String PATH = "/v1/familyties/lastnames/Smith";

    @DynamicPropertySource
    static void microserviceBaseUrl(DynamicPropertyRegistry registry) {
        // Started here, because the application context reads the base URL before any test method runs
        if (!microservice.isRunning()) {
            microservice.start();
        }
        // With a trailing slash, which the MFA drops, so that the path doesn't start with two
        registry.add("mfe-adapter.microservice.base-url", () -> microservice.baseUrl() + "/");
    }

    @AfterAll
    static void stopMicroservice() {
        microservice.stop();
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        microservice.resetAll();
        microservice.stubFor(get(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(200)));
        mockMvc = TestSessions.mockMvc(context);
    }

    @Test
    @DisplayName("the path goes to the microservice's base URL, without a doubled slash")
    void path() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH))
                .andExpect(status().isOk());

        microservice.verify(getRequestedFor(urlEqualTo(PATH)));
    }

    @Test
    @DisplayName("characters that a URI can't hold, which a server may let through in the query, are percent-encoded")
    void illegalCharactersEncoded() throws Exception {
        // As the server presents a query with braces, which Tomcat lets through with server.tomcat.relaxed-query-chars
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH)
                        .with(request -> {
                            request.setQueryString("filter={first}");
                            return request;
                        }))
                .andExpect(status().isOk());

        microservice.verify(getRequestedFor(urlEqualTo(PATH + "?filter=%7Bfirst%7D")));
    }

    @Test
    @DisplayName("the MFE's own headers reach the microservice, its cookies and hop-by-hop headers don't")
    void headers() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH)
                        .header("X-Request-Id", "42")
                        .header("TE", "trailers")
                        .header("Cookie", "theme=dark"))
                .andExpect(status().isOk());

        microservice.verify(getRequestedFor(urlEqualTo(PATH))
                .withHeader("X-Request-Id", equalTo("42"))
                .withHeader("TE", absent())
                .withHeader("Cookie", absent()));
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.gateway-trust.enabled=true",
            "mfe-adapter.api-gateway.trusted-subjects=api-gateway"
    })
    @DisplayName("with gateway trust on")
    class GatewayTrust {

        @Test
        @DisplayName("the microservice receives the scope that the trusted gateway granted")
        void scopeForwarded() throws Exception {
            mockMvc.perform(GatewayTrustTest.fromGateway(
                            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH),
                            "CN=api-gateway", "audit"))
                    .andExpect(status().isOk());

            microservice.verify(getRequestedFor(urlEqualTo(PATH))
                    .withHeader("X-API-Key-Scope", equalTo("AUDIT")));
        }
    }
}
