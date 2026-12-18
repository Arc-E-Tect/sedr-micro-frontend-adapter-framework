package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test of error propagation through the reference MFA: the framework's
 * security chain, controllers and outbound adapter, as the auto-configuration
 * provides them, in front of a real HTTP server (WireMock) standing in for the
 * microservice.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@ActiveProfiles("test")
@DisplayName("Error propagation from the microservice to the MFE")
class UpstreamErrorPropagationTest {

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());

    private static final String NOT_FOUND_PROBLEM = """
            {"title":"Not Found","status":404,
             "detail":"No person with last name Ghost","instance":"/v1/familyties/lastnames/Ghost"}""";
    private static final String CONFLICT_PROBLEM = """
            {"title":"Conflict","status":409,
             "detail":"Person Ada Lovelace already exists","instance":"/v1/familyties"}""";
    private static final String SERVER_ERROR_PROBLEM = """
            {"title":"Internal Server Error","status":500,
             "detail":"An unexpected error occurred","instance":"/v1/familyties/lastnames/Smith"}""";

    @DynamicPropertySource
    static void microserviceBaseUrl(DynamicPropertyRegistry registry) {
        // Started here, because the application context reads the base URL before any test method runs
        microservice.start();
        registry.add("mfe-adapter.microservice.base-url", microservice::baseUrl);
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
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    @DisplayName("the microservice's 404 reaches the MFE as 404, with its body and headers")
    void notFound_isForwarded() throws Exception {
        microservice.stubFor(get(urlEqualTo("/v1/familyties/lastnames/Ghost")).willReturn(aResponse()
                .withStatus(404)
                .withHeader("Content-Type", "application/problem+json")
                .withHeader("X-Custom-Header", "keep-me")
                .withBody(NOT_FOUND_PROBLEM)));

        mockMvc.perform(MockMvcRequestBuilders.get("/v1/familyties/lastnames/Ghost"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Custom-Header", "keep-me"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(NOT_FOUND_PROBLEM, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("the microservice's redirect reaches the MFE: the MFA doesn't follow it")
    void redirect_isForwarded() throws Exception {
        microservice.stubFor(get(urlEqualTo("/v1/familyties/lastnames/Old")).willReturn(aResponse()
                .withStatus(302).withHeader("Location", "/v1/familyties/lastnames/New")));
        microservice.stubFor(get(urlEqualTo("/v1/familyties/lastnames/New")).willReturn(aResponse().withStatus(200)));

        mockMvc.perform(MockMvcRequestBuilders.get("/v1/familyties/lastnames/Old"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/v1/familyties/lastnames/New"));
    }

    @Test
    @DisplayName("the microservice's 409 reaches the MFE as 409, with its body")
    void conflict_isForwarded() throws Exception {
        microservice.stubFor(post(urlEqualTo("/v1/familyties")).willReturn(aResponse()
                .withStatus(409)
                .withHeader("Content-Type", "application/problem+json")
                .withBody(CONFLICT_PROBLEM)));

        mockMvc.perform(MockMvcRequestBuilders.post("/v1/familyties")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ada\",\"lastName\":\"Lovelace\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(CONFLICT_PROBLEM, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("the microservice's 500 reaches the MFE as 500, with its body")
    void serverError_isForwarded() throws Exception {
        microservice.stubFor(get(urlEqualTo("/v1/familyties/lastnames/Smith")).willReturn(aResponse()
                .withStatus(500)
                .withHeader("Content-Type", "application/problem+json")
                .withBody(SERVER_ERROR_PROBLEM)));

        mockMvc.perform(MockMvcRequestBuilders.get("/v1/familyties/lastnames/Smith"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(SERVER_ERROR_PROBLEM, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("a failure inside the MFA reaches the MFE as 500 problem details, without internal details")
    void mfaFailure_is500Problem() throws Exception {
        microservice.stubFor(get(urlEqualTo("/v1/familyties/lastnames/boom")).willReturn(aResponse().withStatus(200).withBody("{}")));

        mockMvc.perform(MockMvcRequestBuilders.get("/v1/familyties/lastnames/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").doesNotExist())
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.instance").value("/v1/familyties/lastnames/boom"))
                .andExpect(content().string(not(containsString("transformer bug"))));
    }

    /**
     * A response transformer with a bug, standing in for a failure inside the MFA.
     */
    @TestConfiguration
    static class FailingTransformerConfiguration {

        @Bean
        ResponseTransformer failingOnBoom() {
            return new ResponseTransformer() {
                @Override
                public ProxiedResponse transform(ProxiedResponse response, ProxiedRequest originalRequest) {
                    if (originalRequest.getPath().endsWith("/boom")) {
                        throw new NullPointerException("transformer bug");
                    }
                    return response;
                }
            };
        }
    }
}
