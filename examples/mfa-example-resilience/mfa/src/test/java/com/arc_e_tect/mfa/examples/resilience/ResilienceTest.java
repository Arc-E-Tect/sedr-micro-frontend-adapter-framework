package com.arc_e_tect.mfa.examples.resilience;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The example as it runs, with its own settings for the circuit breaker, in front of a stub for
 * the microservice.
 * Each test reads persons with a last name of its own, because the cached reads are kept
 * for the whole application.
 */
@SpringBootTest
@ActiveProfiles("resilience")
@DisplayName("The resilience MFA")
class ResilienceTest {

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

    @Test
    @DisplayName("answers a read that worked before from its cache while the microservice can't be reached")
    void unreachable() throws Exception {
        String path = "/v1/familyties/lastnames/Jansen";
        microserviceAnswers(okJson("[{\"firstName\":\"Jan\",\"lastName\":\"Jansen\"}]"));
        mockMvc.perform(get(path)).andExpect(status().isOk());

        microserviceAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

        expectCached(mockMvc.perform(get(path)), "unreachable")
                .andExpect(jsonPath("$[0].firstName").value("Jan"));
    }

    @Test
    @DisplayName("opens the circuit after repeated failures, and then answers cached reads without calling the microservice")
    void open() throws Exception {
        String path = "/v1/familyties/lastnames/DeVries";
        microserviceAnswers(okJson("[]"));
        mockMvc.perform(get(path)).andExpect(status().isOk());
        microserviceAnswers(aResponse().withStatus(503));

        // Four failures in five calls: more than half, so the circuit opens
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(get(path));
        }

        expectCached(mockMvc.perform(get(path)), "circuit-open");
        microservice.verify(5, anyRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("answers a read that it has no answer for with 503 while the microservice can't be reached")
    void unknownRead() throws Exception {
        microserviceAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

        expectUnavailable(mockMvc.perform(get("/v1/familyties/lastnames/Bakker")));
    }

    @Test
    @DisplayName("answers a write with 503 while the microservice can't be reached")
    void write() throws Exception {
        microserviceAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

        expectUnavailable(mockMvc.perform(post("/v1/familyties")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Piet\",\"lastName\":\"Visser\"}")));
    }

    private static ResultActions expectCached(ResultActions result, String detail) throws Exception {
        return result
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Status", "MFA; hit; detail=" + detail))
                .andExpect(header().string("Age", matchesPattern("\\d+")));
    }

    private static void expectUnavailable(ResultActions result) throws Exception {
        result
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("The microservice is unavailable"));
    }

    private static void microserviceAnswers(ResponseDefinitionBuilder answer) {
        microservice.stubFor(com.github.tomakehurst.wiremock.client.WireMock.any(anyUrl()).willReturn(answer));
    }
}
