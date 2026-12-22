package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.headers.HeaderPolicy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionedPath;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

/**
 * Forwards a request of the MFE to the microservice, through the request pipeline, and returns
 * the microservice's answer.
 *
 * <p>The catch-all {@link MfeAdapterProxyController} uses it for the operations the MFA exposes.
 * An MFA whose own controllers map the operations of its contract calls {@link #forward} from
 * each of them, with {@code mfe-adapter.catch-all-proxy.enabled=false}; marked
 * {@link MfeAdapterErrors}, such a controller answers failures with the framework's problem details.
 *
 * <p>When a {@link VersionExtractionStrategy} bean is present, the API version
 * is extracted from the request and stored on {@link ProxiedRequest#getVersion()}.
 * A frontend channel in the path is stored on {@link ProxiedRequest#getChannel()}.
 *
 * <p>Only the MFE's request headers that the {@link HeaderPolicy} allows enter the request
 * pipeline, with the {@code Forwarded} header the MFA sets.
 * The microservice's response, whatever its status, is returned to the MFE
 * with its status, body and the headers the pipeline returns: those of the microservice that
 * the header policy allows, and those the MFA's own response transformers add.
 */
public class MfeAdapterProxy {

    private static final Logger log = LoggerFactory.getLogger(MfeAdapterProxy.class);

    private final HandleRequestUseCase handleRequestUseCase;
    private final VersionExtractionStrategy versionExtractionStrategy;
    private final Function<HttpServletRequest, Optional<UserToken>> userToken;
    private final HeaderPolicy headerPolicy;

    /** A proxy that passes on the user token as it is in the session. */
    public MfeAdapterProxy(HandleRequestUseCase handleRequestUseCase,
                           Optional<VersionExtractionStrategy> versionExtractionStrategy,
                           HeaderPolicy headerPolicy) {
        this(handleRequestUseCase, versionExtractionStrategy, UserSession::userToken, headerPolicy);
    }

    /**
     * @param handleRequestUseCase      the request pipeline
     * @param versionExtractionStrategy reads the API version; empty for none
     * @param userToken                 finds the user token of a request, such as {@link ValidUserToken#of}
     * @param headerPolicy              decides which of the MFE's headers enter the pipeline
     */
    public MfeAdapterProxy(HandleRequestUseCase handleRequestUseCase,
                           Optional<VersionExtractionStrategy> versionExtractionStrategy,
                           Function<HttpServletRequest, Optional<UserToken>> userToken,
                           HeaderPolicy headerPolicy) {
        this.handleRequestUseCase = handleRequestUseCase;
        this.userToken = userToken;
        this.headerPolicy = headerPolicy;
        this.versionExtractionStrategy = versionExtractionStrategy.orElse(null);
        if (this.versionExtractionStrategy == null) {
            log.info("No VersionExtractionStrategy bean configured – version extraction is disabled");
        } else {
            log.info("Version extraction enabled via {}", this.versionExtractionStrategy.getClass().getSimpleName());
        }
    }

    /**
     * Forwards the request to the microservice.
     *
     * @param httpRequest the MFE's request
     * @return the microservice's answer, whatever its status
     * @throws IOException when the request body cannot be read
     */
    public ResponseEntity<byte[]> forward(HttpServletRequest httpRequest) throws IOException {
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
                .headers(headerPolicy.fromMfe(httpRequest))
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
}
