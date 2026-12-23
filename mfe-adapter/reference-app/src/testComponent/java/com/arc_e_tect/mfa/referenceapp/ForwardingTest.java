package com.arc_e_tect.mfa.referenceapp;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
    @DisplayName("under a servlet context path, the path within the application goes to the microservice, with its query string")
    void contextPath() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/mfa" + PATH)
                        .contextPath("/mfa")
                        .queryParam("page", "1"))
                .andExpect(status().isOk());

        microservice.verify(getRequestedFor(urlEqualTo(PATH + "?page=1")));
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
    @DisplayName("the MFE's headers that the header policy allows reach the microservice; others, its cookies, hop-by-hop headers and its own forwarding headers don't")
    void requestHeaders() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH)
                        .header("accept", "application/json")
                        .header("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")
                        .header("X-Request-Id", "42")
                        .header("TE", "trailers")
                        .header("Cookie", "theme=dark")
                        .header("Forwarded", "for=203.0.113.1;host=evil.example")
                        .header("X-Forwarded-For", "203.0.113.1"))
                .andExpect(status().isOk());

        microservice.verify(getRequestedFor(urlEqualTo(PATH))
                .withHeader("Accept", equalTo("application/json"))
                .withHeader("traceparent", equalTo("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"))
                .withHeader("X-Request-Id", absent())
                .withHeader("TE", absent())
                .withHeader("Cookie", absent())
                .withHeader("X-Forwarded-For", absent())
                .withHeader("Forwarded", equalTo("for=127.0.0.1;host=localhost;proto=http")));
    }

    @Test
    @DisplayName("a header that the MFE's Connection names doesn't reach the microservice, though the header policy allows it")
    void requestConnectionNominated() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH)
                        .header("Connection", "Accept-Language")
                        .header("Accept-Language", "nl")
                        .header("Accept", "application/json"))
                .andExpect(status().isOk());

        microservice.verify(getRequestedFor(urlEqualTo(PATH))
                .withHeader("Accept", equalTo("application/json"))
                .withHeader("Accept-Language", absent())
                .withHeader("Connection", absent()));
    }

    @Test
    @DisplayName("a header that the microservice's Connection names doesn't reach the MFE, though the header policy allows it")
    void responseConnectionNominated() throws Exception {
        microservice.stubFor(get(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Connection", "ETag")
                .withHeader("ETag", "\"1\"")
                .withHeader("Cache-Control", "max-age=60")));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60"))
                .andExpect(header().doesNotExist("ETag"));
    }

    @Test
    @DisplayName("the microservice's headers that the header policy allows reach the MFE; Set-Cookie and others don't")
    void responseHeaders() throws Exception {
        microservice.stubFor(get(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Cache-Control", "max-age=60")
                .withHeader("Set-Cookie", "MSSESSION=abc; Path=/")
                .withHeader("X-Internal-Node", "ms-3")));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60"))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(header().doesNotExist("X-Internal-Node"));
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.headers.request.allowed=X-Request-Id",
            "mfe-adapter.headers.response.allowed=X-Total-Count"
    })
    @DisplayName("with headers that the MFA allows")
    class AllowedHeaders {

        @Test
        @DisplayName("they cross in both directions")
        void cross() throws Exception {
            microservice.stubFor(get(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(200)
                    .withHeader("X-Total-Count", "42")));

            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH)
                            .header("x-request-id", "42"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Total-Count", "42"));

            microservice.verify(getRequestedFor(urlEqualTo(PATH)).withHeader("X-Request-Id", equalTo("42")));
        }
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

        @Test
        @DisplayName("the gateway's own headers don't reach the microservice")
        void gatewayHeadersNotForwarded() throws Exception {
            mockMvc.perform(GatewayTrustTest.fromGateway(
                            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH),
                            "CN=api-gateway", "audit"))
                    .andExpect(status().isOk());

            microservice.verify(getRequestedFor(urlEqualTo(PATH)).withHeader("X-API-Key-Validated", absent()));
        }
    }
}
