package com.arc_e_tect.mfa.examples.security.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

/**
 * The gateway's routes. A path without a route gets 404 and never reaches the MFA.
 */
@Configuration
class GatewayRoutes {

    /**
     * Login, callback and logout. The browser reaches them through redirects, which
     * can't carry an API key.
     */
    @Bean
    RouterFunction<ServerResponse> login(GatewayProperties properties) {
        return route("login")
                .route(path("/auth/**"), http())
                .before(ApiKeyFilter::withoutGatewayHeaders)
                .before(uri(properties.mfaUri()))
                .build();
    }

    /**
     * The MFA's API and its health, for the MFEs with a known API key.
     */
    @Bean
    RouterFunction<ServerResponse> mfa(GatewayProperties properties, ApiKeyFilter apiKey) {
        return route("mfa")
                .route(path("/v1/**").or(path("/actuator/health")), http())
                .filter(apiKey)
                .before(uri(properties.mfaUri()))
                .build();
    }
}
