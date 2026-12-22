package com.arc_e_tect.mfa.examples.security.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Checks the MFE's API key and replaces it with the headers the MFA trusts.
 *
 * <p>An API key in a browser application is public: it identifies the calling
 * application, not the user, and is no substitute for the MFA's session.
 *
 * <p>A missing or unknown key gets {@code 403 Forbidden}, not 401: the MFE answers
 * a 401 by sending the user to the login page, and logging in doesn't help here.
 */
@Component
class ApiKeyFilter implements HandlerFilterFunction<ServerResponse, ServerResponse> {

    static final String API_KEY = "X-API-Key";
    static final String VALIDATED = "X-API-Key-Validated";
    static final String SCOPE = "X-API-Key-Scope";

    private final GatewayProperties properties;

    ApiKeyFilter(GatewayProperties properties) {
        this.properties = properties;
    }

    @Override
    public ServerResponse filter(ServerRequest request, HandlerFunction<ServerResponse> next) throws Exception {
        String apiKey = request.headers().firstHeader(API_KEY);
        ApiKeyScope scope = apiKey == null ? null : properties.apiKeys().get(apiKey);
        if (scope == null) {
            return ServerResponse.status(HttpStatus.FORBIDDEN)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "A valid API key is required"));
        }
        return next.handle(ServerRequest.from(withoutGatewayHeaders(request))
                .header(VALIDATED, "true")
                .header(SCOPE, scope.name())
                .build());
    }

    /**
     * Only the gateway may set these headers, so whatever the caller sent is dropped.
     */
    static ServerRequest withoutGatewayHeaders(ServerRequest request) {
        return ServerRequest.from(request)
                .headers(headers -> {
                    headers.remove(API_KEY);
                    headers.remove(VALIDATED);
                    headers.remove(SCOPE);
                })
                .build();
    }
}
