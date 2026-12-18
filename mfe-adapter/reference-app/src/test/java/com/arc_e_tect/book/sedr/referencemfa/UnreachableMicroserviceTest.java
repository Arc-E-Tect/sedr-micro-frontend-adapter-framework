package com.arc_e_tect.book.sedr.referencemfa;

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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test of the reference MFA when the microservice cannot be reached:
 * the base URL points to a port nothing listens on.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@ActiveProfiles("test")
@DisplayName("The microservice cannot be reached")
class UnreachableMicroserviceTest {

    @DynamicPropertySource
    static void unreachableBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("mfe-adapter.microservice.base-url", () -> "http://localhost:" + closedPort());
    }

    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    @DisplayName("the MFE gets 503 problem details")
    void unreachable_is503Problem() throws Exception {
        mockMvc.perform(get("/v1/familyties/lastnames/Smith"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").doesNotExist())
                .andExpect(jsonPath("$.title").value("Service Unavailable"))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").value("The microservice is unavailable"))
                .andExpect(jsonPath("$.instance").value("/v1/familyties/lastnames/Smith"));
    }
}
