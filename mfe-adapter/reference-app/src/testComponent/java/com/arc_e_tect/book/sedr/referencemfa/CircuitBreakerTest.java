package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The circuit breaker around the microservice, in the running application, with Spring Cloud
 * Circuit Breaker's Resilience4j implementation and a stub for the microservice.
 * The circuit opens after two counted failures in a row and stays open for a second.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false",
        "mfe-adapter.microservice.circuit-breaker.enabled=true",
        CircuitBreakerTest.BREAKER + "sliding-window-type=COUNT_BASED",
        CircuitBreakerTest.BREAKER + "sliding-window-size=2",
        CircuitBreakerTest.BREAKER + "minimum-number-of-calls=2",
        CircuitBreakerTest.BREAKER + "failure-rate-threshold=100",
        CircuitBreakerTest.BREAKER + "wait-duration-in-open-state=" + CircuitBreakerTest.OPEN_MILLIS + "ms",
        CircuitBreakerTest.BREAKER + "permitted-number-of-calls-in-half-open-state=1",
        "spring.http.serviceclient.microservice.read-timeout=2s"
})
@ActiveProfiles("test")
@DisplayName("The circuit breaker around the microservice")
class CircuitBreakerTest {

    static final String BREAKER = "resilience4j.circuitbreaker.instances.microservice.";
    static final int OPEN_MILLIS = 1_000;

    private static final String PATH = "/v1/familyties/lastnames/Smith";
    private static final String OVERLOADED = """
            {"title":"Service Unavailable","status":503,"detail":"Too many requests"}""";

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());

    @DynamicPropertySource
    static void microserviceBaseUrl(DynamicPropertyRegistry registry) {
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

    @Autowired
    private CircuitBreakerRegistry breakers;

    private MockMvc mockMvc;

    @BeforeEach
    void closedCircuit() {
        microservice.resetAll();
        breakers.circuitBreaker("microservice").reset();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {502, 503, 504})
    @DisplayName("opens after answers that say the microservice is overloaded or down; until then they reach the MFE:")
    void failedAnswers(int status) throws Exception {
        microserviceAnswers(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/problem+json").withBody(OVERLOADED));

        for (int i = 0; i < 2; i++) {
            request().andExpect(status().is(status)).andExpect(content().json(OVERLOADED));
        }

        expectOpen();
    }

    @Test
    @DisplayName("opens when the microservice can't be reached")
    void unreachable() throws Exception {
        microserviceAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

        for (int i = 0; i < 2; i++) {
            request().andExpect(status().isServiceUnavailable());
        }

        expectOpen();
    }

    @Test
    @DisplayName("opens when the microservice doesn't respond in time")
    void timeouts() throws Exception {
        microserviceAnswers(okJson("[]").withFixedDelay(2_500));

        for (int i = 0; i < 2; i++) {
            request().andExpect(status().isGatewayTimeout());
        }

        expectOpen();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {400, 404, 409, 500})
    @DisplayName("stays closed after other error answers, which may come from one bad request:")
    void otherErrors(int status) throws Exception {
        microserviceAnswers(aResponse().withStatus(status));

        for (int i = 0; i < 3; i++) {
            request().andExpect(status().is(status));
        }

        microservice.verify(3, anyRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("lets a slow but healthy answer arrive: the timeouts are the microservice's own")
    void slowAnswer() throws Exception {
        microserviceAnswers(okJson("[\"Smith\"]").withFixedDelay(1_500));

        request().andExpect(status().isOk()).andExpect(content().json("[\"Smith\"]"));
    }

    @Test
    @DisplayName("after a while lets one request through, and closes when it succeeds")
    void recovers() throws Exception {
        open();
        microserviceAnswers(okJson("[\"Smith\"]"));

        Thread.sleep(OPEN_MILLIS + 200);

        request().andExpect(status().isOk());
        request().andExpect(status().isOk());
        microservice.verify(2 + 2, anyRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("after a while lets one request through, and opens again when it fails")
    void staysOpen() throws Exception {
        open();

        Thread.sleep(OPEN_MILLIS + 200);

        request().andExpect(status().isServiceUnavailable()).andExpect(content().json(OVERLOADED));
        expectOpen(3);
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.microservice.circuit-breaker.enabled=false")
    @DisplayName("switched off")
    class SwitchedOff {

        @Test
        @DisplayName("never opens: every request reaches the microservice")
        void neverOpens() throws Exception {
            microserviceAnswers(aResponse().withStatus(503));

            for (int i = 0; i < 3; i++) {
                request().andExpect(status().isServiceUnavailable());
            }

            microservice.verify(3, anyRequestedFor(anyUrl()));
        }
    }

    @Nested
    @DisplayName("with a fallback of the MFA's own")
    class OwnFallback {

        @Test
        @DisplayName("answers with it when the microservice can't be reached")
        void unreachable() throws Exception {
            microserviceAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

            expectCached(request());
        }

        @Test
        @DisplayName("answers with it when the circuit is open, without calling the microservice")
        void open() throws Exception {
            CircuitBreakerTest.this.open();

            expectCached(request());

            microservice.verify(2, anyRequestedFor(anyUrl()));
        }

        @Test
        @DisplayName("gets the microservice's answer, which it may pass on")
        void failedAnswer() throws Exception {
            microserviceAnswers(aResponse().withStatus(503).withBody(OVERLOADED));

            request().andExpect(status().isServiceUnavailable()).andExpect(content().json(OVERLOADED));
        }

        private void expectCached(ResultActions result) throws Exception {
            result.andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$[0]").value("Smith (cached)"));
        }

        /**
         * A fallback that answers from a cache, standing in for the whitepaper's cached reads.
         */
        @TestConfiguration
        static class CachedReads {

            @Bean
            FallbackStrategy cachedReads() {
                ProxiedResponse cached = ProxiedResponse.builder()
                        .statusCode(200)
                        .headers(Map.of("Content-Type", List.of(MediaType.APPLICATION_JSON_VALUE)))
                        .body("[\"Smith (cached)\"]".getBytes(StandardCharsets.UTF_8))
                        .build();
                return (request, failure) -> switch (failure) {
                    case MicroserviceFailure.CircuitOpen open -> cached;
                    case MicroserviceFailure.Unavailable unavailable -> cached;
                    case MicroserviceFailure.FailedAnswer failed -> failed.response();
                };
            }
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "spring.cloud.circuitbreaker.resilience4j.disable-time-limiter-map.microservice=false",
            "resilience4j.timelimiter.instances.microservice.timeout-duration=300ms"
    })
    @DisplayName("with a time limit of the MFA's own, shorter than the microservice's timeouts")
    class TimeLimit {

        @Test
        @DisplayName("a call that takes longer → 504, as when the microservice doesn't respond in time")
        void cutOff() throws Exception {
            microserviceAnswers(okJson("[]").withFixedDelay(1_500));

            request()
                    .andExpect(status().isGatewayTimeout())
                    .andExpect(jsonPath("$.detail").value("The microservice did not respond in time"));
        }
    }

    // Two failures in a row open the circuit
    private void open() throws Exception {
        microserviceAnswers(aResponse().withStatus(503)
                .withHeader("Content-Type", "application/problem+json").withBody(OVERLOADED));
        for (int i = 0; i < 2; i++) {
            request();
        }
    }

    private void expectOpen() throws Exception {
        expectOpen(2);
    }

    // The MFA answers itself, and the microservice has seen only the requests before
    private void expectOpen(int requestsBefore) throws Exception {
        request()
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").value("The microservice is unavailable"));
        microservice.verify(requestsBefore, anyRequestedFor(anyUrl()));
    }

    private ResultActions request() throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH));
    }

    private static void microserviceAnswers(ResponseDefinitionBuilder answer) {
        microservice.stubFor(get(anyUrl()).willReturn(answer));
    }
}
