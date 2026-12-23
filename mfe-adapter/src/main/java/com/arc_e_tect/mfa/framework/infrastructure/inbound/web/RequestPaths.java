package com.arc_e_tect.mfa.framework.infrastructure.inbound.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.server.RequestPath;

/**
 * The path of a request within the application: the request URI without the servlet context
 * path ({@code server.servlet.context-path}) and without the query string.
 *
 * <p>The framework matches exposed operations, reads the API version, exempts paths from gateway
 * trust and forwards to the microservice with this path, so that an MFA behaves the same under
 * a context path as at the root.
 * A custom {@link com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.VersionExtractionStrategy}
 * uses it too.
 *
 * <p>The path is raw, as the MFE sent it: still percent-encoded, with its matrix parameters.
 * Logs and problem details keep the full request URI, which is what the client called.
 */
public final class RequestPaths {

    private RequestPaths() {
    }

    /**
     * @param request the inbound request
     * @return the path within the application, such as {@code /v1/items} for the request URI
     *         {@code /mfa/v1/items} under the context path {@code /mfa}
     */
    public static String pathWithinApplication(HttpServletRequest request) {
        return RequestPath.parse(request.getRequestURI(), request.getContextPath()).pathWithinApplication().value();
    }
}
