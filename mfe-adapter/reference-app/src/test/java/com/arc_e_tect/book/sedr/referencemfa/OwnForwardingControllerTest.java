package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterErrors;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxy;
import com.github.tomakehurst.wiremock.WireMockServer;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An MFA whose own controllers map the operations it offers, each forwarding with the
 * framework's {@link MfeAdapterProxy}, and with the catch-all {@code /**} controller switched off:
 * what a controller doesn't map, the MFA doesn't serve.
 */
@SpringBootTest(properties = {
        "mfe-adapter.catch-all-proxy.enabled=false",
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@Import(OwnForwardingControllerTest.PersonsController.class)
@ActiveProfiles("test")
@DisplayName("An MFA's own forwarding controller")
class OwnForwardingControllerTest {

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());

    @DynamicPropertySource
    static void microserviceBaseUrl(DynamicPropertyRegistry registry) {
        // Started here, because the application context reads the base URL before any test method runs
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

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        microservice.resetAll();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    @DisplayName("forwards the operation it maps, and returns the microservice's answer")
    void mappedOperation_isForwarded() throws Exception {
        microservice.stubFor(get(urlEqualTo("/v1/familyties/lastnames/Smith"))
                .willReturn(okJson("{\"lastName\":\"Smith\"}")));

        mockMvc.perform(MockMvcRequestBuilders.get("/v1/familyties/lastnames/Smith"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"lastName\":\"Smith\"}"));

        microservice.verify(1, getRequestedFor(urlEqualTo("/v1/familyties/lastnames/Smith")));
    }

    @Test
    @DisplayName("doesn't serve what no controller maps, even an exposed operation: the catch-all is off")
    void unmappedOperation_isNotForwarded() throws Exception {
        // POST /v1/familyties is in the reference MFA's exposed operations, which only the catch-all uses
        mockMvc.perform(MockMvcRequestBuilders.post("/v1/familyties").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        microservice.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("answers a method its controller doesn't map on a mapped path with problem details")
    void unmappedMethod_isNotForwarded() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/v1/familyties/lastnames/Smith"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405));

        microservice.verify(0, anyRequestedFor(anyUrl()));
    }

    // The controller an MFA writes: one mapping per operation of its contract
    @TestConfiguration
    @RestController
    @MfeAdapterErrors
    static class PersonsController {

        private final MfeAdapterProxy proxy;

        PersonsController(MfeAdapterProxy proxy) {
            this.proxy = proxy;
        }

        @GetMapping("/v1/familyties/lastnames/{lastName}")
        ResponseEntity<byte[]> findByLastName(HttpServletRequest request) throws IOException {
            return proxy.forward(request);
        }
    }
}
