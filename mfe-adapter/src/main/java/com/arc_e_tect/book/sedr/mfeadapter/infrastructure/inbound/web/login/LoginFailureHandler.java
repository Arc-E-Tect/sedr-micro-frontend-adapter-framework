package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ProblemDetailWriter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.UpstreamFailures;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.stream.Stream;

/**
 * Answers a login that fails with problem details: {@code 400} for a page that isn't
 * allowed, {@code 504}, {@code 503} or {@code 502} when the OIDC Provider fails, and {@code 401} for
 * everything else.
 *
 * <p>The answer doesn't say which check a callback failed, nor repeat what the request
 * said; the log has the reason.
 */
class LoginFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(LoginFailureHandler.class);
    private static final String OIDC_PROVIDER = "OIDC provider";

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException failure) throws IOException {
        if (has(failure, PageNotAllowedException.class)) {
            log.warn("Login rejected: the page after login is not allowed");
            ProblemDetailWriter.write(request, response, HttpStatus.BAD_REQUEST, "The redirect_uri is not allowed");
        } else if (UpstreamFailures.isTimeout(failure)) {
            log.warn("Login failed: the OIDC provider did not respond in time", failure);
            ProblemDetailWriter.write(request, response, HttpStatus.GATEWAY_TIMEOUT,
                    new UpstreamTimeoutException(OIDC_PROVIDER, failure).getMessage());
        } else if (has(failure, UpstreamUnavailableException.class) || has(failure, ResourceAccessException.class)) {
            log.warn("Login failed: the OIDC provider is unavailable", failure);
            ProblemDetailWriter.write(request, response, HttpStatus.SERVICE_UNAVAILABLE,
                    new UpstreamUnavailableException(OIDC_PROVIDER, failure).getMessage());
        } else if (has(failure, BadUpstreamResponseException.class) || has(failure, RestClientException.class)
                || (has(failure, JwtException.class) && !has(failure, BadJwtException.class))) {
            // A JwtException that isn't a BadJwtException: the ID token couldn't be checked at all
            log.warn("Login failed: the OIDC provider returned an unusable response", failure);
            ProblemDetailWriter.write(request, response, HttpStatus.BAD_GATEWAY,
                    new BadUpstreamResponseException(OIDC_PROVIDER, failure).getMessage());
        } else {
            // The message can hold text from the request, so it stays on one line
            log.warn("Login failed: {}", String.valueOf(failure.getMessage()).replaceAll("\\p{Cntrl}", " "));
            ProblemDetailWriter.write(request, response, HttpStatus.UNAUTHORIZED, "The login failed");
        }
    }

    private static boolean has(Throwable failure, Class<? extends Throwable> type) {
        return Stream.iterate(failure, cause -> cause != null, Throwable::getCause).anyMatch(type::isInstance);
    }
}
