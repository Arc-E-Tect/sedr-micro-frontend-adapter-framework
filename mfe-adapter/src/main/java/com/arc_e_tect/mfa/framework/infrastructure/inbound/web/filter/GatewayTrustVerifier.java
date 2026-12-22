package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Optional;

/**
 * SPI that decides whether a request comes through the API Gateway, and with
 * which API-key scope.
 *
 * <p>Active with {@code mfe-adapter.security.gateway-trust.enabled=true}, through
 * the {@link GatewayTrustFilter}.
 * The default is the {@link X509GatewayTrustVerifier}; a bean of this type
 * that the application defines replaces it.
 *
 * @see X509GatewayTrustVerifier
 * @see GatewayTrustFilter
 */
@FunctionalInterface
public interface GatewayTrustVerifier {

    /**
     * Verifies the request and, if it is trusted, returns the {@link ApiKeyScope}
     * granted by the API Gateway.
     *
     * <p>Return {@link Optional#empty()} to reject the request with
     * {@code 403 Forbidden}.  Return a non-empty {@code Optional} to allow
     * the request and carry the granted scope downstream.
     *
     * @param request the inbound HTTP request
     * @return the granted scope, or empty to reject
     */
    Optional<ApiKeyScope> verify(HttpServletRequest request);
}
