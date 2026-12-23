package com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter;

import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.ProblemDetailWriter;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Servlet filter of the gateway-trust capability
 * ({@code mfe-adapter.security.gateway-trust.enabled=true}): lets a request
 * through only when the {@link GatewayTrustVerifier} trusts it, and answers
 * {@code 403 Forbidden} with problem details otherwise.
 *
 * <p>When the verification succeeds the granted {@link ApiKeyScope} is stored
 * as a request attribute under the key {@value #SCOPE_ATTRIBUTE}, so downstream
 * components can make scope-aware decisions.
 *
 * <p>The actuator health and info endpoints are always exempt.
 * With login on, so are the login endpoints ({@code /auth/**}): the browser
 * reaches them through redirects, which carry no proof of the gateway.
 * With login off, {@code /auth/**} is an ordinary path to the microservice and
 * is verified like any other.
 *
 * @see GatewayTrustVerifier
 * @see X509GatewayTrustVerifier
 */
@Order(1)
public class GatewayTrustFilter extends OncePerRequestFilter {

    /** Request attribute key under which the granted {@link ApiKeyScope} is stored. */
    public static final String SCOPE_ATTRIBUTE = "mfa.api-key-scope";

    private static final Logger log = LoggerFactory.getLogger(GatewayTrustFilter.class);

    private final GatewayTrustVerifier verifier;
    private final boolean loginEnabled;

    /**
     * @param verifier     decides whether a request is trusted
     * @param loginEnabled whether the login capability is on, which exempts {@code /auth/**}
     */
    public GatewayTrustFilter(GatewayTrustVerifier verifier, boolean loginEnabled) {
        this.verifier = verifier;
        this.loginEnabled = loginEnabled;
        log.info("Gateway trust verified by {}", verifier.getClass().getSimpleName());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = RequestPaths.pathWithinApplication(request);
        return path.startsWith("/actuator/health")
                || path.startsWith("/actuator/info")
                || (loginEnabled && path.startsWith("/auth/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {
        Optional<ApiKeyScope> scope = verifier.verify(request);
        if (scope.isEmpty()) {
            ProblemDetailWriter.write(request, response, HttpStatus.FORBIDDEN, "API key validation required");
            return;
        }
        request.setAttribute(SCOPE_ATTRIBUTE, scope.get());
        filterChain.doFilter(request, response);
    }
}
