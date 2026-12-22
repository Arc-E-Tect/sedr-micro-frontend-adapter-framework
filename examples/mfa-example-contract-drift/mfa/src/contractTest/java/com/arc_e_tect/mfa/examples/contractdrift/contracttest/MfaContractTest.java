package com.arc_e_tect.mfa.examples.contractdrift.contracttest;

import com.arc_e_tect.mfa.examples.contractdrift.contract.ContractCase;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.restdocs.RestDocumentationContextProvider;
import org.springframework.restdocs.RestDocumentationExtension;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.restdocs.webtestclient.WebTestClientRestDocumentation.documentationConfiguration;

/**
 * The target of the generated contract tests: the MFA, started by Spring Boot on a random port,
 * with the microservice played by WireMock serving the stubs the API-Only TranscriberJ generated
 * from the same contract. The requests travel as real HTTP, so they meet the MFA's controllers
 * exactly as the MFE's do.
 *
 * <p>This MFA forwards every request unchanged, so the microservice's answer to a case is the
 * answer the MFA promises; the stubs serve each case's answer, and no state is arranged.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("contract-drift")
@ExtendWith(RestDocumentationExtension.class)
abstract class MfaContractTest {

    // Shared by every contract test class, like the application context that holds its address;
    // it stops with the test JVM
    private static final WireMockServer microservice = new WireMockServer(wireMockConfig()
            .dynamicPort()
            .usingFilesUnderDirectory(System.getProperty("mfa-api.stubs")));

    @DynamicPropertySource
    static void microserviceBaseUrl(DynamicPropertyRegistry registry) {
        // Started here, because the application context reads the base URL before any test runs
        if (!microservice.isRunning()) {
            microservice.start();
        }
        registry.add("mfe-adapter.microservice.base-url", microservice::baseUrl);
    }

    @LocalServerPort
    private int port;

    private WebTestClient client;

    @BeforeEach
    void bindClientToTheMfa(RestDocumentationContextProvider restDocumentation) {
        client = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .filter(documentationConfiguration(restDocumentation))
                .build();
    }

    /**
     * The client, bound to the running MFA.
     *
     * @return the client
     */
    public WebTestClient client() {
        return client;
    }

    /**
     * Nothing to arrange: the stubs serve the answer of every case.
     *
     * @param contractCase the case about to be sent
     */
    public void arrangeState(ContractCase contractCase) {
        // The microservice is a double, which serves the case's answer whatever ran before
    }
}
