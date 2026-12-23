package com.arc_e_tect.mfa.examples.security.gateway;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The example's API gateway in front of a real HTTP server (WireMock) standing in
 * for the MFA: it checks the MFE's API key, replaces it with the headers the MFA
 * trusts, and never passes on such headers from the caller.
 *
 * <p>Each run builds its own context: a context that Spring kept from an earlier run wouldn't show
 * a change to the gateway's routes, such as one that PIT makes.
 */
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "gateway.api-keys.writer-key=WRITE",
        "gateway.api-keys.reader-key=READ"
})
@DisplayName("The example's API gateway")
class GatewayTest {

    private static final WireMockServer mfa = new WireMockServer(wireMockConfig().dynamicPort());
    private static final String PATH = "/v1/dutch/familyties/lastnames/Smit";

    @DynamicPropertySource
    static void mfaUri(DynamicPropertyRegistry registry) {
        // Started here, because the application context reads the URI before any test method runs
        mfa.start();
        registry.add("gateway.mfa-uri", mfa::baseUrl);
    }

    @AfterAll
    static void stopMfa() {
        mfa.stop();
    }

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        mfa.resetAll();
        mfa.stubFor(any(anyUrl()).willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"personen\":[]}")));
    }

    @Nested
    @DisplayName("with a known API key")
    class KnownKey {

        @Test
        @DisplayName("forwards the request with the validated header and the key's scope, without the key")
        void forwardsWithValidatedHeaders() throws Exception {
            HttpResponse<String> response = send(request(PATH).header("X-API-Key", "writer-key"));

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo("{\"personen\":[]}");
            mfa.verify(getRequestedFor(urlEqualTo(PATH))
                    .withHeader("X-API-Key-Validated", equalTo("true"))
                    .withHeader("X-API-Key-Scope", equalTo("WRITE"))
                    .withHeader("X-API-Key", absent()));
        }

        @Test
        @DisplayName("replaces the gateway headers a caller sends itself: the key's own scope counts")
        void replacesSpoofedHeaders() throws Exception {
            send(request(PATH)
                    .header("X-API-Key", "reader-key")
                    .header("X-API-Key-Validated", "true")
                    .header("X-API-Key-Scope", "WRITE"));

            mfa.verify(getRequestedFor(urlEqualTo(PATH))
                    .withHeader("X-API-Key-Scope", equalTo("READ")));
            assertThat(mfa.getAllServeEvents().getFirst().getRequest().getHeaders()
                    .getHeader("X-API-Key-Scope").values()).containsExactly("READ");
        }
    }

    @Nested
    @DisplayName("without a known API key")
    class UnknownKey {

        @Test
        @DisplayName("no API key → 403 problem details, and the MFA is not called")
        void noKey_isRejected() throws Exception {
            HttpResponse<String> response = send(request(PATH));

            assertRejected(response);
        }

        @Test
        @DisplayName("an unknown API key → 403 problem details, and the MFA is not called")
        void unknownKey_isRejected() throws Exception {
            HttpResponse<String> response = send(request(PATH).header("X-API-Key", "made-up-key"));

            assertRejected(response);
        }

        @Test
        @DisplayName("the gateway headers sent by the caller itself → 403, and the MFA is not called")
        void spoofedHeadersWithoutKey_areRejected() throws Exception {
            HttpResponse<String> response = send(request(PATH)
                    .header("X-API-Key-Validated", "true")
                    .header("X-API-Key-Scope", "WRITE"));

            assertRejected(response);
        }

        private void assertRejected(HttpResponse<String> response) {
            assertThat(response.statusCode()).isEqualTo(403);
            assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
            assertThat(response.body())
                    .contains("\"status\":403")
                    .contains("\"detail\":\"A valid API key is required\"");
            mfa.verify(0, anyRequestedFor(anyUrl()));
        }
    }

    @Nested
    @DisplayName("on the login endpoints")
    class Login {

        @Test
        @DisplayName("forwards a browser redirect without an API key, as the MFA's login needs")
        void forwardsWithoutKey() throws Exception {
            HttpResponse<String> response = send(request("/auth/login"));

            assertThat(response.statusCode()).isEqualTo(200);
            mfa.verify(getRequestedFor(urlEqualTo("/auth/login")));
        }

        @Test
        @DisplayName("passes on no gateway headers a caller sends itself")
        void dropsSpoofedHeaders() throws Exception {
            send(request("/auth/login")
                    .header("X-API-Key-Validated", "true")
                    .header("X-API-Key-Scope", "WRITE"));

            mfa.verify(getRequestedFor(urlEqualTo("/auth/login"))
                    .withHeader("X-API-Key-Validated", absent())
                    .withHeader("X-API-Key-Scope", absent()));
        }

        @Test
        @DisplayName("passes the MFA's 302 to the login on with its status and address, as the API description says")
        void passesLoginRedirectOn() throws Exception {
            mfa.stubFor(get(urlPathEqualTo("/auth/login")).willReturn(aResponse()
                    .withStatus(302)
                    .withHeader("Location", "https://idp.example/authorize")));

            HttpResponse<String> response = send(request("/auth/login?redirect_uri=/persons"));

            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("Location")).hasValue("https://idp.example/authorize");
        }

        @Test
        @DisplayName("passes the MFA's 302 after a logout form on with its status and address, as the API description says")
        void passesLogoutRedirectOn() throws Exception {
            mfa.stubFor(post(urlEqualTo("/auth/logout")).willReturn(aResponse()
                    .withStatus(302)
                    .withHeader("Location", "/")));

            HttpResponse<String> response = send(request("/auth/logout")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("_csrf=token")));

            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("Location")).hasValue("/");
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
