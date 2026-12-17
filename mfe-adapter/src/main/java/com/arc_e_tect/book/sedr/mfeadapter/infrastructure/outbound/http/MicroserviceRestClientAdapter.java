package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.RelayedToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.PassThroughRoutingStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RoutingStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Adapter that forwards HTTP requests to the associated microservice using the
 * {@code microserviceWebClient}.
 *
 * <p>The token reaches the microservice only through a {@link TokenRelay}
 * (token-relay capability), which sets its headers after the inbound headers
 * are copied; without one the microservice receives no token.
 * The microservice's response, whatever its
 * status, is mapped to a {@link ProxiedResponse} with its status, body and
 * forwardable headers, and returned to the calling application service: an
 * error answer of the microservice, such as {@code 404} or {@code 409}, reaches
 * the MFE as it is.
 * Only a microservice that cannot be reached raises an
 * {@link UpstreamUnavailableException}, or its subclass {@code UpstreamTimeoutException}
 * when it doesn't respond in time.
 *
 * <p>When a {@link RoutingStrategy} bean is present, the forwarding path is
 * resolved through it; otherwise {@link PassThroughRoutingStrategy} is used.
 * The request goes to {@code mfe-adapter.microservice.base-url} followed by that
 * path and the query string, exactly as the MFE encoded them; a path that would
 * leave the microservice, such as an absolute URL, is rejected.
 *
 * <p>When {@code mfe-adapter.api-gateway.forward-scope=true} (the default) and
 * the request carries a non-null API-key scope, the scope is added to the
 * forwarded request as the header configured in
 * {@code mfe-adapter.api-gateway.scope-header}.
 */
public class MicroserviceRestClientAdapter implements MicroserviceClientPort {

    private static final Logger log = LoggerFactory.getLogger(MicroserviceRestClientAdapter.class);
    private static final String MICROSERVICE = "microservice";
    // RFC 3986 unreserved and sub-delimiter characters, ':', '@', '/', '?', and '%' of what is already encoded
    private static final String ALLOWED =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~!$&'()*+,;=:@/?%";
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private final WebClient webClient;
    private final MfeAdapterProperties mfeAdapterProperties;
    private final RoutingStrategy routingStrategy;
    private final TokenRelay tokenRelay;

    public MicroserviceRestClientAdapter(@Qualifier("microserviceWebClient") WebClient webClient,
                                          MfeAdapterProperties mfeAdapterProperties,
                                          Optional<RoutingStrategy> routingStrategy,
                                          Optional<TokenRelay> tokenRelay) {
        this.webClient = webClient;
        this.mfeAdapterProperties = mfeAdapterProperties;
        this.routingStrategy = routingStrategy.orElseGet(PassThroughRoutingStrategy::new);
        this.tokenRelay = tokenRelay.orElse(null);
        log.info("Routing strategy: {}", this.routingStrategy.getClass().getSimpleName());
    }

    @Override
    public ProxiedResponse forward(ProxiedRequest request, RelayedToken token) {
        URI uri = buildUri(request);
        log.debug("Forwarding {} {} to MS: {}", request.getMethod(), request.getPath(), uri);

        MfeAdapterProperties.ApiGateway ag = mfeAdapterProperties.getApiGateway();
        boolean forwardScope = ag.isForwardScope() && request.getApiKeyScope() != null;

        ResponseEntity<byte[]> msResponse = UpstreamCalls.call(MICROSERVICE, () -> webClient
                .method(HttpMethod.valueOf(request.getMethod()))
                .uri(uri)
                .headers(headers -> {
                    request.getHeaders().forEach(
                            (name, values) -> {
                                if (isForwardableHeader(name)) {
                                    headers.addAll(name, values);
                                }
                            });
                    if (forwardScope) {
                        headers.set(ag.getScopeHeader(), request.getApiKeyScope().name());
                    }
                    if (tokenRelay != null && token != null) {
                        tokenRelay.relay(headers, token);
                    }
                })
                .bodyValue(request.getBody())
                // Every status is an answer to forward, so no status raises an exception
                .exchangeToMono(response -> response.toEntity(byte[].class))
                .block());
        Objects.requireNonNull(msResponse, "toEntity always emits a response");

        Map<String, List<String>> responseHeaders = new LinkedHashMap<>();
        msResponse.getHeaders().forEach((name, values) -> {
            if (isForwardableResponseHeader(name)) {
                responseHeaders.put(name, values);
            }
        });

        return ProxiedResponse.builder()
                .statusCode(msResponse.getStatusCode().value())
                .headers(responseHeaders)
                .body(msResponse.getBody())
                .build();
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    /**
     * The microservice's base URL followed by the resolved path and the query
     * string, as the MFE sent them: already percent-encoded, so neither encoded
     * again nor expanded as a URI template. Characters a URI cannot hold, such
     * as braces, are percent-encoded.
     *
     * <p>Only a path that starts with a single {@code /} is accepted, so the
     * request always goes to the microservice's host, whatever the routing
     * strategy returns.
     */
    private URI buildUri(ProxiedRequest request) {
        String path = routingStrategy.resolvePath(request);
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalStateException("The routing strategy's path '" + path
                    + "' does not resolve to a path of the microservice");
        }
        String baseUrl = mfeAdapterProperties.getMicroservice().getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String query = request.getQueryString();
        String target = baseUrl + encodeIllegalCharacters(path)
                + (query != null && !query.isBlank() ? "?" + encodeIllegalCharacters(query) : "");
        return URI.create(target);
    }

    // Percent-encodes, as UTF-8, every character that is not allowed in a path or query
    private static String encodeIllegalCharacters(String value) {
        StringBuilder encoded = new StringBuilder(value.length());
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            char c = (char) (b & 0xFF);
            if (c < 0x80 && ALLOWED.indexOf(c) >= 0) {
                encoded.append(c);
            } else {
                encoded.append('%').append(HEX[(b >> 4) & 0x0F]).append(HEX[b & 0x0F]);
            }
        }
        return encoded.toString();
    }

    private boolean isForwardableHeader(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        // Hop-by-hop, MFA-internal, and scope headers that must not be forwarded from inbound;
        // Host and Content-Length belong to the outbound request, which sets its own
        return switch (lower) {
            case "connection", "keep-alive", "proxy-authenticate",
                 "proxy-authorization", "te", "trailer", "transfer-encoding",
                 "upgrade", "cookie", "authorization", "host", "content-length",
                 "x-api-key", "x-api-key-validated", "x-api-key-scope", "x-xsrf-token" -> false;
            default -> true;
        };
    }

    private boolean isForwardableResponseHeader(String name) {
        if (name == null) return false;
        // Hop-by-hop headers must not be forwarded from the upstream response.
        // Spring Boot will apply its own Transfer-Encoding/Content-Length when
        // writing the ResponseEntity, so forwarding these from the MS would
        // produce duplicate headers and break chunked-encoding parsing on the client.
        return switch (name.toLowerCase()) {
            case "transfer-encoding", "content-length", "connection",
                 "keep-alive", "te", "trailer", "upgrade" -> false;
            default -> true;
        };
    }
}
