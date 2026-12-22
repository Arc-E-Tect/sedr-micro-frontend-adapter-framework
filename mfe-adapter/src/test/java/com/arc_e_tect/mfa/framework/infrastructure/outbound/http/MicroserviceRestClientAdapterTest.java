package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.MfeAdapterException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.BearerTokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RoutingStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.headers.HeaderPolicy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.netty.channel.ConnectTimeoutException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Component test of the outbound adapter against a real HTTP server (WireMock)
 * standing in for the microservice.
 */
@DisplayName("MicroserviceRestClientAdapter")
class MicroserviceRestClientAdapterTest {

    private static final WireMockServer microservice = new WireMockServer(wireMockConfig().dynamicPort());

    private MfeAdapterProperties props;
    private MicroserviceRestClientAdapter adapter;

    @BeforeAll
    static void startMicroservice() {
        microservice.start();
    }

    @AfterAll
    static void stopMicroservice() {
        microservice.stop();
    }

    @BeforeEach
    void setUp() {
        microservice.resetAll();
        props = new MfeAdapterProperties();
        adapter = adapterFor(microservice.baseUrl(), Optional.empty());
        microservice.stubFor(any(anyUrl()).willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\":1}")));
    }

    private MicroserviceRestClientAdapter adapterFor(String baseUrl, Optional<RoutingStrategy> routingStrategy) {
        return adapterFor(baseUrl, routingStrategy, Optional.empty());
    }

    private MicroserviceRestClientAdapter adapterFor(String baseUrl, Optional<RoutingStrategy> routingStrategy,
                                                     Optional<TokenRelay> tokenRelay) {
        props.getMicroservice().setBaseUrl(baseUrl);
        return new MicroserviceRestClientAdapter(
                WebClient.builder().baseUrl(baseUrl).build(), props, routingStrategy, tokenRelay, new HeaderPolicy(props));
    }

    private static ProxiedRequest get(String path) {
        return ProxiedRequest.builder().method("GET").path(path).build();
    }

    // -----------------------------------------------------------------
    // The microservice's response, whatever its status, is returned as is
    // -----------------------------------------------------------------

    @ParameterizedTest(name = "status {0}")
    @ValueSource(ints = {200, 400, 404, 409, 500})
    @DisplayName("forward – the microservice's status, body and allowed headers are returned, whatever the status")
    void forward_anyStatus_returnsStatusBodyAndHeaders(int status) {
        microservice.stubFor(any(urlEqualTo("/v1/familyties")).willReturn(aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withHeader("Cache-Control", "no-store")
                .withBody("{\"message\":\"status " + status + "\"}")));

        ProxiedResponse response = adapter.forward(get("/v1/familyties"), null);

        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(new String(response.getBody())).isEqualTo("{\"message\":\"status " + status + "\"}");
        assertThat(response.getHeaders()).containsEntry("Cache-Control", List.of("no-store"));
        assertThat(response.getHeaders()).containsEntry("Content-Type", List.of("application/json"));
    }

    @Test
    @DisplayName("forward – an error response without a body is returned with its status")
    void forward_errorWithoutBody_returnsStatus() {
        microservice.stubFor(any(urlEqualTo("/v1/familyties/42")).willReturn(aResponse().withStatus(404)));

        ProxiedResponse response = adapter.forward(get("/v1/familyties/42"), null);

        assertThat(response.getStatusCode()).isEqualTo(404);
        assertThat(response.getBody()).isNullOrEmpty();
    }

    @Test
    @DisplayName("forward – the response headers pass the header policy: hop-by-hop headers, Set-Cookie and unlisted headers are not returned")
    void forward_responseHeaders_passTheHeaderPolicy() {
        props.getHeaders().getResponse().setAllowed(List.of("X-Total-Count"));
        MicroserviceRestClientAdapter configured = adapterFor(microservice.baseUrl(), Optional.empty());
        microservice.stubFor(any(urlEqualTo("/v1/familyties")).willReturn(aResponse()
                .withStatus(200)
                .withHeader("Connection", "keep-alive")
                .withHeader("Keep-Alive", "timeout=5")
                .withHeader("Set-Cookie", "MSSESSION=abc; Path=/")
                .withHeader("X-Internal-Node", "ms-3")
                .withHeader("X-Total-Count", "42")
                .withHeader("ETag", "\"1\"")
                .withBody("{}")));

        ProxiedResponse response = configured.forward(get("/v1/familyties"), null);

        assertThat(response.getHeaders().keySet())
                .noneMatch(name -> name.equalsIgnoreCase("Content-Length"))
                .noneMatch(name -> name.equalsIgnoreCase("Transfer-Encoding"))
                .noneMatch(name -> name.equalsIgnoreCase("Connection"))
                .noneMatch(name -> name.equalsIgnoreCase("Keep-Alive"))
                .noneMatch(name -> name.equalsIgnoreCase("Set-Cookie"))
                .noneMatch(name -> name.equalsIgnoreCase("X-Internal-Node"));
        assertThat(response.getHeaders()).containsKeys("etag", "x-total-count");
    }

    // -----------------------------------------------------------------
    // The forwarded request
    // -----------------------------------------------------------------

    @Test
    @DisplayName("forward – with an inner token and the Bearer token relay → sent as a Bearer token")
    void forward_withInnerTokenAndBearerRelay_sendsBearerToken() {
        MicroserviceRestClientAdapter relaying = adapterFor(microservice.baseUrl(), Optional.empty(),
                Optional.of(new BearerTokenRelay()));
        InnerToken token = new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300));

        relaying.forward(get("/v1/familyties"), token);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Authorization", equalTo("Bearer tok-xyz")));
    }

    @Test
    @DisplayName("forward – with an inner token and an alternative token relay → the alternative decides the headers")
    void forward_withInnerTokenAndAlternativeRelay_sendsWhatTheRelaySets() {
        TokenRelay alternative = (headers, innerToken) -> headers.set("X-Inner-Token", innerToken.tokenValue());
        MicroserviceRestClientAdapter relaying = adapterFor(microservice.baseUrl(), Optional.empty(),
                Optional.of(alternative));
        InnerToken token = new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300));

        relaying.forward(get("/v1/familyties"), token);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("X-Inner-Token", equalTo("tok-xyz"))
                .withHeader("Authorization", absent()));
    }

    @Test
    @DisplayName("forward – a header the token relay sets replaces the inbound header of that name")
    void forward_withTokenRelay_replacesTheInboundHeader() {
        TokenRelay alternative = (headers, innerToken) -> headers.set("X-Inner-Token", innerToken.tokenValue());
        MicroserviceRestClientAdapter relaying = adapterFor(microservice.baseUrl(), Optional.empty(),
                Optional.of(alternative));
        ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties")
                .headers(Map.of("X-Inner-Token", List.of("sent-by-the-mfe"))).build();

        relaying.forward(request, new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300)));

        assertThat(microservice.getAllServeEvents().getFirst().getRequest().header("X-Inner-Token").values())
                .containsExactly("tok-xyz");
    }

    @Test
    @DisplayName("forward – an alternative token relay can use the claims of an inner token")
    void forward_withAlternativeRelay_canUseTheInnerTokensClaims() {
        TokenRelay roles = (headers, token) -> {
            if (token instanceof InnerToken innerToken) {
                headers.set("X-Roles", String.valueOf(innerToken.getClaim("roles")));
            }
        };
        MicroserviceRestClientAdapter relaying = adapterFor(microservice.baseUrl(), Optional.empty(),
                Optional.of(roles));

        relaying.forward(get("/v1/familyties"),
                new InnerToken("tok-xyz", Map.of("roles", "ADMIN"), Instant.now().plusSeconds(300)));

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties")).withHeader("X-Roles", equalTo("ADMIN")));
    }

    @Test
    @DisplayName("forward – with a user token and the Bearer token relay → sent as a Bearer token")
    void forward_withUserTokenAndBearerRelay_sendsBearerToken() {
        MicroserviceRestClientAdapter relaying = adapterFor(microservice.baseUrl(), Optional.empty(),
                Optional.of(new BearerTokenRelay()));

        relaying.forward(get("/v1/familyties"),
                new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe"));

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Authorization", equalTo("Bearer user-token")));
    }

    @Test
    @DisplayName("forward – with an inner token but no token relay → no Authorization header")
    void forward_withInnerTokenWithoutRelay_sendsNoAuthorization() {
        InnerToken token = new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300));

        adapter.forward(get("/v1/familyties"), token);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Authorization", absent()));
    }

    @Test
    @DisplayName("forward – without an inner token → the relay is not asked and no Authorization header is sent")
    void forward_withoutInnerToken_sendsNoAuthorization() {
        TokenRelay mustNotBeAsked = (headers, innerToken) -> {
            throw new AssertionError("relay() must not be called without an inner token");
        };
        MicroserviceRestClientAdapter relaying = adapterFor(microservice.baseUrl(), Optional.empty(),
                Optional.of(mustNotBeAsked));

        relaying.forward(get("/v1/familyties"), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Authorization", absent()));
    }

    @Test
    @DisplayName("forward – the query string is forwarded")
    void forward_withQueryString_forwardsQuery() {
        ProxiedRequest request = ProxiedRequest.builder()
                .method("GET").path("/v1/familyties").queryString("page=1&size=10").build();

        adapter.forward(request, null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties?page=1&size=10")));
    }

    @Test
    @DisplayName("forward – the request body is forwarded")
    void forward_withBody_forwardsBody() {
        ProxiedRequest request = ProxiedRequest.builder()
                .method("POST").path("/v1/familyties")
                .headers(Map.of("Content-Type", List.of("application/json")))
                .body("{\"firstName\":\"Ada\"}".getBytes())
                .build();

        adapter.forward(request, null);

        microservice.verify(postRequestedFor(urlEqualTo("/v1/familyties"))
                .withRequestBody(equalTo("{\"firstName\":\"Ada\"}")));
    }

    @Test
    @DisplayName("forward – the request's headers, which the header policy checked when the MFA received them, are passed on as the pipeline left them; the hop-by-hop headers are not")
    void forward_headers_arePassedOnAsThePipelineLeftThem() {
        Map<String, List<String>> headers = new HashMap<>();
        headers.put("Accept", List.of("application/json"));
        headers.put("X-Added-By-A-Transformer", List.of("on purpose"));
        headers.put("Connection", List.of("keep-alive"));
        headers.put("Keep-Alive", List.of("timeout=5"));
        headers.put(null, List.of("a header without a name"));
        ProxiedRequest request = ProxiedRequest.builder()
                .method("GET").path("/v1/familyties").headers(headers).build();

        adapter.forward(request, null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Accept", equalTo("application/json"))
                .withHeader("X-Added-By-A-Transformer", equalTo("on purpose"))
                .withHeader("Keep-Alive", absent()));
    }

    @Test
    @DisplayName("forward – with an API-key scope and forward-scope=true → scope header sent")
    void forward_withApiKeyScope_sendsScopeHeader() {
        ProxiedRequest request = ProxiedRequest.builder()
                .method("GET").path("/v1/familyties").apiKeyScope(ApiKeyScope.READ).build();

        adapter.forward(request, null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("X-API-Key-Scope", equalTo("READ")));
    }

    @Test
    @DisplayName("forward – with an API-key scope and forward-scope=false → no scope header")
    void forward_forwardScopeOff_sendsNoScopeHeader() {
        props.getApiGateway().setForwardScope(false);
        ProxiedRequest request = ProxiedRequest.builder()
                .method("GET").path("/v1/familyties").apiKeyScope(ApiKeyScope.READ).build();

        adapter.forward(request, null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("X-API-Key-Scope", absent()));
    }

    @Test
    @DisplayName("forward – a routing strategy decides the forwarded path")
    void forward_withRoutingStrategy_usesResolvedPath() {
        MicroserviceRestClientAdapter routed = adapterFor(microservice.baseUrl(),
                Optional.of(request -> "/v1/familyties" + request.getPath()));

        routed.forward(get("/lastnames/Smith"), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties/lastnames/Smith")));
    }

    // -----------------------------------------------------------------
    // The forwarded URI: as the MFE sent it, and always to the microservice
    // -----------------------------------------------------------------

    @Test
    @DisplayName("forward – a percent-encoded path reaches the microservice exactly as sent")
    void forward_encodedPath_arrivesUnchanged() {
        adapter.forward(get("/v1/familyties/lastnames/Andr%C3%A9%20de%20Vries"), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties/lastnames/Andr%C3%A9%20de%20Vries")));
    }

    @Test
    @DisplayName("forward – a percent-encoded query string reaches the microservice exactly as sent")
    void forward_encodedQuery_arrivesUnchanged() {
        adapter.forward(ProxiedRequest.builder().method("GET").path("/v1/familyties")
                .queryString("name=John%20Doe&plus=a%2Bb").build(), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties?name=John%20Doe&plus=a%2Bb")));
    }

    @Test
    @DisplayName("forward – braces in the path and the query are not a URI template: they arrive encoded")
    void forward_braces_arriveEncoded() {
        adapter.forward(ProxiedRequest.builder().method("GET").path("/v1/{x}")
                .queryString("filter={x}").build(), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/%7Bx%7D?filter=%7Bx%7D")));
    }

    @Test
    @DisplayName("forward – a base URL with a path keeps that path in front of the forwarded path")
    void forward_baseUrlWithPath_prefixesPath() {
        MicroserviceRestClientAdapter prefixed = adapterFor(microservice.baseUrl() + "/api", Optional.empty());

        prefixed.forward(get("/v1/familyties"), null);

        microservice.verify(getRequestedFor(urlEqualTo("/api/v1/familyties")));
    }

    @Test
    @DisplayName("forward – a base URL ending in a slash does not double the slash in front of the path")
    void forward_baseUrlWithTrailingSlash_hasSingleSlash() {
        MicroserviceRestClientAdapter trailing = adapterFor(microservice.baseUrl() + "/", Optional.empty());

        trailing.forward(get("/v1/familyties"), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties")));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"absolute", "network-path", "relative"})
    @DisplayName("forward – a routing strategy that resolves outside the microservice is rejected before any call")
    void forward_routingOutsideMicroservice_isRejected(String kind) {
        WireMockServer otherHost = new WireMockServer(wireMockConfig().dynamicPort());
        otherHost.start();
        try {
            String resolved = switch (kind) {
                case "absolute" -> otherHost.baseUrl() + "/steal";
                case "network-path" -> "//localhost:" + otherHost.port() + "/steal";
                default -> "steal";
            };
            MicroserviceRestClientAdapter routed = adapterFor(microservice.baseUrl(), Optional.of(request -> resolved));

            assertThatThrownBy(() -> routed.forward(get("/v1/familyties"), null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("does not resolve to a path of the microservice");
            assertThat(otherHost.getAllServeEvents()).isEmpty();
            assertThat(microservice.getAllServeEvents()).isEmpty();
        } finally {
            otherHost.stop();
        }
    }

    @Test
    @DisplayName("forward – the inbound Host header is not forwarded: the microservice gets its own host")
    void forward_inboundHost_isNotForwarded() {
        adapter.forward(ProxiedRequest.builder().method("GET").path("/v1/familyties")
                .headers(Map.of("Host", List.of("mfa.example.com"))).build(), null);

        microservice.verify(getRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Host", equalTo("localhost:" + microservice.port())));
    }

    @Test
    @Timeout(10)
    @DisplayName("forward – the inbound Content-Length is not forwarded: the forwarded body sets its own")
    void forward_inboundContentLength_isNotForwarded() {
        adapter.forward(ProxiedRequest.builder().method("POST").path("/v1/familyties")
                .headers(Map.of("Content-Length", List.of("999")))
                .body("{\"id\":1}".getBytes()).build(), null);

        microservice.verify(postRequestedFor(urlEqualTo("/v1/familyties"))
                .withHeader("Content-Length", equalTo("8")));
    }

    // -----------------------------------------------------------------
    // The microservice cannot be reached
    // -----------------------------------------------------------------

    @Test
    @DisplayName("forward – the microservice cannot be reached → UpstreamUnavailableException")
    void forward_microserviceUnreachable_throwsUpstreamUnavailable() throws IOException {
        MicroserviceRestClientAdapter unreachable = adapterFor("http://localhost:" + closedPort(), Optional.empty());

        assertThatThrownBy(() -> unreachable.forward(get("/v1/familyties"), null))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("The microservice is unavailable");
    }

    @Test
    @DisplayName("forward – the microservice doesn't accept a connection in time → it did not respond in time")
    void forward_connectTimeout_isReportedAsTimeout() {
        props.getMicroservice().setBaseUrl("http://ms.example.com");
        WebClient webClient = WebClient.builder().exchangeFunction(request -> Mono.error(new WebClientRequestException(
                new ConnectTimeoutException("connection timed out"), request.method(), request.url(), request.headers())))
                .build();
        MicroserviceRestClientAdapter slow = new MicroserviceRestClientAdapter(
                webClient, props, Optional.empty(), Optional.empty(), new HeaderPolicy(props));

        assertThatThrownBy(() -> slow.forward(get("/v1/familyties"), null))
                .isInstanceOf(MfeAdapterException.class)
                .hasMessage("The microservice did not respond in time");
    }

    private static int closedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
