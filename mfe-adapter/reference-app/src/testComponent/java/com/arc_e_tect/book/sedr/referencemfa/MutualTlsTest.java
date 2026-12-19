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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Mutual TLS from the MFA to the microservice, through Spring Boot's SSL bundles, in the
 * running application. The microservice is a stub that accepts only connections with a client
 * certificate that it trusts.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false",
        "mfe-adapter.security.mtls.enabled=true",
        "spring.http.serviceclient.microservice.ssl.bundle=mfa"
})
@ActiveProfiles("test")
@DisplayName("Mutual TLS to the microservice")
class MutualTlsTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";

    private static final TestCertificates certificates = TestCertificates.create();
    private static final WireMockServer microservice = new WireMockServer(wireMockConfig()
            .httpDisabled(true)
            .dynamicHttpsPort()
            .keystoreType("PKCS12").keystorePath(certificates.path("server"))
            .keystorePassword(certificates.password()).keyManagerPassword(certificates.password())
            .needClientAuth(true)
            .trustStoreType("PKCS12").trustStorePath(certificates.path("trusts-client"))
            .trustStorePassword(certificates.password()));

    @DynamicPropertySource
    static void microservice(DynamicPropertyRegistry registry) {
        if (!microservice.isRunning()) {
            microservice.start();
        }
        registry.add("mfe-adapter.microservice.base-url", () -> "https://localhost:" + microservice.httpsPort());
        bundle(registry, "mfa", "client", "trusts-server");
        bundle(registry, "no-certificate", null, "trusts-server");
        bundle(registry, "stranger", "stranger", "trusts-server");
        bundle(registry, "distrusts-microservice", "client", "trusts-stranger");
    }

    private static void bundle(DynamicPropertyRegistry registry, String name, String keyStore, String trustStore) {
        for (String property : certificates.bundle(name, keyStore, trustStore)) {
            String[] keyAndValue = property.split("=", 2);
            registry.add(keyAndValue[0], () -> keyAndValue[1]);
        }
    }

    @AfterAll
    static void stopMicroservice() {
        microservice.stop();
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void microserviceAnswers() {
        microservice.resetAll();
        microservice.stubFor(get(anyUrl()).willReturn(okJson("[\"Smith\"]")));
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    @DisplayName("reaches a microservice that requires a client certificate, with the bundle of spring.http.serviceclient.microservice")
    void withClientCertificate() throws Exception {
        request().andExpect(status().isOk()).andExpect(content().json("[\"Smith\"]"));
    }

    @Nested
    @TestPropertySource(properties = {
            "spring.http.serviceclient.microservice.ssl.bundle=",
            "spring.http.clients.ssl.bundle=mfa"})
    @DisplayName("with the bundle of spring.http.clients, for every service")
    class BundleForEveryClient {

        @Test
        @DisplayName("reaches the microservice")
        void reaches() throws Exception {
            request().andExpect(status().isOk());
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.mtls.enabled=false",
            "spring.http.serviceclient.microservice.ssl.bundle=no-certificate"})
    @DisplayName("without a client certificate")
    class WithoutClientCertificate {

        @Test
        @DisplayName("gets no connection: 503")
        void refused() throws Exception {
            expectUnavailable(request());
        }
    }

    @Nested
    @TestPropertySource(properties = "spring.http.serviceclient.microservice.ssl.bundle=stranger")
    @DisplayName("with a client certificate that the microservice doesn't trust")
    class UntrustedClientCertificate {

        @Test
        @DisplayName("gets no connection: 503")
        void refused() throws Exception {
            expectUnavailable(request());
        }
    }

    @Nested
    @TestPropertySource(properties = "spring.http.serviceclient.microservice.ssl.bundle=distrusts-microservice")
    @DisplayName("with a trust store that doesn't trust the microservice's certificate")
    class UntrustedServerCertificate {

        @Test
        @DisplayName("doesn't connect: 503")
        void refused() throws Exception {
            expectUnavailable(request());
        }
    }

    private ResultActions request() throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PATH));
    }

    private static void expectUnavailable(ResultActions result) throws Exception {
        result.andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("The microservice is unavailable"));
    }
}
