package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyScope;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionedPath;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Catch-all controller that proxies the operations the MFA exposes to the
 * associated microservice.
 *
 * <p>The controller is intentionally generic: it maps {@code /**}, forwards only the
 * operations of {@link ExposedOperations}, which answers {@code 404} for any other, and
 * delegates all routing decisions to the application service layer.
 * MFA-specific behaviour is injected through the SPI interfaces
 * ({@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer},
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer},
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator}).
 *
 * <p>When a {@link VersionExtractionStrategy} bean is present, the API version
 * is extracted from the request and stored on {@link ProxiedRequest#getVersion()}.
 * A frontend channel in the path is stored on {@link ProxiedRequest#getChannel()}.
 *
 * <p>The microservice's response, whatever its status, is returned to the MFE
 * with its status, body and forwardable headers.
 * Failures are answered by {@link MfeAdapterExceptionHandler}.
 */
@RestController
public class MfeAdapterProxyController {

    private static final Logger log = LoggerFactory.getLogger(MfeAdapterProxyController.class);

    private final HandleRequestUseCase handleRequestUseCase;
    private final VersionExtractionStrategy versionExtractionStrategy;
    private final Function<HttpServletRequest, Optional<UserToken>> userToken;
    private final ExposedOperations exposedOperations;

    /** A proxy that passes on the user token as it is in the session. */
    public MfeAdapterProxyController(HandleRequestUseCase handleRequestUseCase,
                               Optional<VersionExtractionStrategy> versionExtractionStrategy,
                               ExposedOperations exposedOperations) {
        this(handleRequestUseCase, versionExtractionStrategy, UserSession::userToken, exposedOperations);
    }

    /**
     * @param handleRequestUseCase      the request pipeline
     * @param versionExtractionStrategy reads the API version; empty for none
     * @param userToken                 finds the user token of a request, such as {@link ValidUserToken#of}
     * @param exposedOperations         the operations that are forwarded
     */
    public MfeAdapterProxyController(HandleRequestUseCase handleRequestUseCase,
                               Optional<VersionExtractionStrategy> versionExtractionStrategy,
                               Function<HttpServletRequest, Optional<UserToken>> userToken,
                               ExposedOperations exposedOperations) {
        this.handleRequestUseCase = handleRequestUseCase;
        this.userToken = userToken;
        this.exposedOperations = exposedOperations;
        this.versionExtractionStrategy = versionExtractionStrategy.orElse(null);
        if (this.versionExtractionStrategy == null) {
            log.info("No VersionExtractionStrategy bean configured – version extraction is disabled");
        } else {
            log.info("Version extraction enabled via {}", this.versionExtractionStrategy.getClass().getSimpleName());
        }
    }

    /**
     * Proxy handler – matches all paths and HTTP methods that reach this
     * controller (everything except the auth and actuator paths), and forwards
     * those that the MFA exposes.
     */
    @RequestMapping("/**")
    public ResponseEntity<byte[]> proxy(HttpServletRequest httpRequest) throws IOException {
        exposedOperations.check(httpRequest);
        ApiKeyScope scope = (ApiKeyScope) httpRequest.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE);

        String path = httpRequest.getRequestURI();
        String version = null;
        String channel = null;
        if (versionExtractionStrategy != null) {
            VersionedPath vp = versionExtractionStrategy.extract(httpRequest);
            if (vp != null) {
                version = vp.version();
                path = vp.strippedPath();
                channel = vp.channel();
            }
        }

        ProxiedRequest request = ProxiedRequest.builder()
                .method(httpRequest.getMethod())
                .path(path)
                .queryString(httpRequest.getQueryString())
                .headers(extractHeaders(httpRequest))
                .body(StreamUtils.copyToByteArray(httpRequest.getInputStream()))
                .apiKeyScope(scope)
                .version(version)
                .channel(channel)
                .build();

        log.debug("Proxying {} {}", request.getMethod(), request.getPath());

        ProxiedResponse response = handleRequestUseCase.handle(
                request, userToken.apply(httpRequest).orElse(null));

        HttpHeaders responseHeaders = new HttpHeaders();
        response.getHeaders().forEach(responseHeaders::addAll);

        return ResponseEntity
                .status(response.getStatusCode())
                .headers(responseHeaders)
                .body(response.getBody());
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    // Every header but the cookies: they are the MFA's own, and the session cookie is a credential
    private Map<String, List<String>> extractHeaders(HttpServletRequest request) {
        Map<String, List<String>> headers = new HashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames != null) {
            while (headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                if (!HttpHeaders.COOKIE.equalsIgnoreCase(name)) {
                    headers.put(name, Collections.list(request.getHeaders(name)));
                }
            }
        }
        return headers;
    }
}
