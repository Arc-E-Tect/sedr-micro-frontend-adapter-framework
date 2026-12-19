package com.arc_e_tect.book.sedr.referencemfa;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Arrays;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Only the operations that the reference MFA lists under {@code mfe-adapter.exposed-operations}
 * reach the microservice; every other request gets {@code 404} from the MFA itself.
 * The reference MFA lists the operations of Family Ties.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@ActiveProfiles("test")
@DisplayName("The operations the MFA exposes")
class ExposedOperationsTest {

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
        microservice.stubFor(any(anyUrl()).willReturn(ok()));
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "POST,   /v1/familyties",
            "GET,    /v1/familyties/lastnames/Smith",
            "DELETE, /v1/familyties/lastnames/Smith",
            "POST,   /v1/familyties/relationships",
            "GET,    /v1/familyties/relationships/parent/lastnames/Smith"})
    @DisplayName("forwards each operation of Family Ties:")
    void forwardsListed(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());

        microservice.verify(1, anyRequestedFor(anyUrl()));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET,    /v1/secrets",
            "GET,    /actuator/env",
            "PUT,    /v1/familyties/lastnames/Smith",
            "GET,    /v1/familyties",
            "GET,    /v1/familyties/lastnames/Smith/children"})
    @DisplayName("answers 404 for anything else, without calling the microservice:")
    void refusesUnlisted(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json("""
                        {"title":"Not Found","status":404,
                         "detail":"The MFA does not offer this operation","instance":"%s"}""".formatted(path),
                        JsonCompareMode.STRICT));

        microservice.verify(0, anyRequestedFor(anyUrl()));
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.exposed-operations.pass-through=true")
    @DisplayName("with pass-through, a development aid,")
    class PassThrough {

        @Test
        @DisplayName("forwards every request")
        void forwardsEverything() throws Exception {
            mockMvc.perform(request(HttpMethod.GET, "/v1/secrets"))
                    .andExpect(status().isOk());

            microservice.verify(1, anyRequestedFor(anyUrl()));
        }
    }

    @Nested
    @DisplayName("refuses to start")
    class RefusesToStart {

        private static final String FIRST = "--mfe-adapter.exposed-operations.operations[0].";

        @Test
        @DisplayName("with an operation that requires a scope, while gateway trust is off")
        void scopeWithoutGatewayTrust() {
            assertRefused("mfe-adapter.exposed-operations.operations[0].scopes",
                    FIRST + "methods=GET", FIRST + "path=/v1/audit", FIRST + "scopes=AUDIT");
        }

        @Test
        @DisplayName("with an operation whose path isn't a path pattern")
        void badPath() {
            assertRefused("mfe-adapter.exposed-operations.operations[0].path",
                    FIRST + "methods=GET", FIRST + "path=/v1/{lastName");
        }

        private static void assertRefused(String property, String... arguments) {
            String[] all = Arrays.copyOf(arguments, arguments.length + 4);
            System.arraycopy(new String[]{
                    "--mfe-adapter.security.login.enabled=false",
                    "--mfe-adapter.security.session.enabled=false",
                    "--mfe-adapter.security.token-exchange.enabled=false",
                    "--mfe-adapter.security.token-relay.enabled=false"}, 0, all, arguments.length, 4);
            assertThatThrownBy(() -> new SpringApplicationBuilder(ReferenceMfaApplication.class)
                    .profiles("test")
                    .run(all).close())
                    .rootCause()
                    .hasMessageContaining(property);
        }
    }
}
