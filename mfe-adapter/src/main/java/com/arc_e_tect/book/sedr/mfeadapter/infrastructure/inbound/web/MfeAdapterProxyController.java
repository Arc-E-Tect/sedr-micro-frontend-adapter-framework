package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Catch-all controller that proxies the operations the MFA exposes to the
 * associated microservice.
 *
 * <p>The controller is intentionally generic: it maps {@code /**}, forwards only the
 * operations of {@link ExposedOperations}, which answers {@code 404} for any other, and
 * leaves the forwarding to the {@link MfeAdapterProxy}.
 * MFA-specific behaviour is injected through the SPI interfaces
 * ({@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer},
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer},
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator}).
 *
 * <p>An MFA whose own controllers map its operations switches it off with
 * {@code mfe-adapter.catch-all-proxy.enabled=false}.
 * Failures are answered by {@link MfeAdapterExceptionHandler}.
 */
@RestController
public class MfeAdapterProxyController {

    private final MfeAdapterProxy proxy;
    private final ExposedOperations exposedOperations;

    /**
     * @param proxy             forwards a request to the microservice
     * @param exposedOperations the operations that are forwarded
     */
    public MfeAdapterProxyController(MfeAdapterProxy proxy, ExposedOperations exposedOperations) {
        this.proxy = proxy;
        this.exposedOperations = exposedOperations;
    }

    /**
     * Proxy handler – matches all paths and HTTP methods that reach this
     * controller (everything except the auth and actuator paths), and forwards
     * those that the MFA exposes.
     */
    @RequestMapping("/**")
    public ResponseEntity<byte[]> proxy(HttpServletRequest httpRequest) throws IOException {
        exposedOperations.check(httpRequest);
        return proxy.forward(httpRequest);
    }
}
