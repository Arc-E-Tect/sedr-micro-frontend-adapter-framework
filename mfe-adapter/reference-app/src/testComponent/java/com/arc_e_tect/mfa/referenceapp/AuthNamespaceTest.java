package com.arc_e_tect.mfa.referenceapp;

import com.github.tomakehurst.wiremock.WireMockServer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * With the login on, {@code /auth} and every path below it belong to the MFA's own endpoints,
 * which need neither a session nor gateway trust: the MFA forwards no request there, also with
 * pass-through, and refuses to start with an exposed operation there.
 * Token relay and token exchange are off here, so nothing else would stop such a request on its
 * way to the microservice.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false",
        "mfe-adapter.exposed-operations.pass-through=true"
})
@ActiveProfiles("test")
@DisplayName("With the login on, the /auth namespace")
class AuthNamespaceTest {

    private static final StubIdentityProvider identityProvider = new StubIdentityProvider();
    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());

    @DynamicPropertySource
    static void dependencies(DynamicPropertyRegistry registry) {
        identityProvider.register(registry);
        // Started here, because the application context reads the base URL before any test method runs
        if (!microservice.isRunning()) {
            microservice.start();
        }
        registry.add("mfe-adapter.microservice.base-url", microservice::baseUrl);
    }

    @AfterAll
    static void stop() {
        identityProvider.stop();
        microservice.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM SPRING_SESSION");
        identityProvider.reset();
        microservice.resetAll();
        microservice.stubFor(any(anyUrl()).willReturn(ok()));
        mockMvc = TestSessions.mockMvc(context);
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET,    /auth",
            "GET,    /auth/unknown",
            "POST,   /auth/session",
            "DELETE, /auth/csrf",
            "PUT,    /auth/a/b/c"})
    @DisplayName("answers 404 for a request that none of the MFA's own endpoints answers, without calling the microservice:")
    void refuses(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(TestSessions.csrfToken()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json("""
                        {"title":"Not Found","status":404,
                         "detail":"The MFA does not offer this operation","instance":"%s"}""".formatted(path),
                        JsonCompareMode.STRICT));

        microservice.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("ends at its segment: a path that only starts with the letters of auth is forwarded")
    void wholeSegment() throws Exception {
        Cookie session = TestSessions.startSession(context);

        mockMvc.perform(get("/authorization/42").cookie(session))
                .andExpect(status().isOk());

        microservice.verify(1, anyRequestedFor(anyUrl()));
    }

    @Test
    @DisplayName("can't hold an exposed operation: the MFA refuses to start, naming it")
    void refusesToStart() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(ReferenceMfaApplication.class)
                .profiles("test")
                .run("--mfe-adapter.security.token-exchange.enabled=false",
                        "--mfe-adapter.security.token-relay.enabled=false",
                        "--spring.security.oauth2.client.provider.oidc.issuer-uri=" + identityProvider.issuerUri(),
                        "--spring.security.oauth2.client.registration.oidc.client-id=" + StubIdentityProvider.CLIENT_ID,
                        "--mfe-adapter.exposed-operations.operations[0].methods=GET",
                        "--mfe-adapter.exposed-operations.operations[0].path=/auth/profile")
                .close())
                .rootCause()
                .hasMessageContaining("mfe-adapter.exposed-operations.operations[0].path");
    }
}
