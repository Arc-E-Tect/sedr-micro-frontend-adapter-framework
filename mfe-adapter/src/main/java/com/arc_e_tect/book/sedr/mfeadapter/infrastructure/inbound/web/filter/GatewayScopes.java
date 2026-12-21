package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.Set;

/**
 * Authorization rules on the API-key scope that the {@link GatewayTrustFilter}
 * verified, for use in a Spring Security filter chain:
 * <pre>{@code
 * http.authorizeHttpRequests(auth -> auth
 *         .requestMatchers("/v1/audit/**").access(GatewayScopes.hasScope(ApiKeyScope.AUDIT))
 *         .anyRequest().access(GatewayScopes.allowsMethod()));
 * }</pre>
 *
 * <p>The scope belongs to the API key, not to the user, so it is not an authority
 * of the request's {@link org.springframework.security.core.Authentication}.
 * A request without a verified scope is always denied.
 */
public final class GatewayScopes {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private GatewayScopes() {
    }

    /**
     * Grants a request whose verified scope is one of the given scopes.
     */
    public static AuthorizationManager<RequestAuthorizationContext> hasScope(ApiKeyScope... scopes) {
        Set<ApiKeyScope> allowed = Set.of(scopes);
        return (authentication, context) -> {
            ApiKeyScope scope = verifiedScope(context.getRequest());
            return new AuthorizationDecision(scope != null && allowed.contains(scope));
        };
    }

    /**
     * Grants a request whose verified scope allows its HTTP method: every scope
     * allows the safe methods (GET, HEAD, OPTIONS), and only
     * {@link ApiKeyScope#WRITE} allows any other.
     */
    public static AuthorizationManager<RequestAuthorizationContext> allowsMethod() {
        AuthorizationManager<RequestAuthorizationContext> anyScope = hasScope(ApiKeyScope.values());
        AuthorizationManager<RequestAuthorizationContext> write = hasScope(ApiKeyScope.WRITE);
        return (authentication, context) ->
                (SAFE_METHODS.contains(context.getRequest().getMethod()) ? anyScope : write)
                        .authorize(authentication, context);
    }

    private static ApiKeyScope verifiedScope(HttpServletRequest request) {
        return (ApiKeyScope) request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE);
    }
}
