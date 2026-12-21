package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.MalformedRequestException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.ValidationException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.Map;

/**
 * The framework's error handling: answers every failure of the framework's
 * controllers with RFC 9457 problem details ({@code application/problem+json}).
 *
 * <ul>
 *   <li>{@code 400} – the MFA cannot read the request, such as a body that isn't well-formed
 *       JSON ({@link MalformedRequestException});</li>
 *   <li>{@code 401} – the request has no valid session ({@link AuthenticationException});</li>
 *   <li>{@code 422} – a request validator rejected the request ({@link ValidationException}),
 *       with an {@code errors} member holding a {@code detail} per validation error;</li>
 *   <li>{@code 502} – a service the MFA depends on answered with an error status or an
 *       unusable body ({@link BadUpstreamResponseException});</li>
 *   <li>{@code 503} – a service behind the MFA cannot be reached
 *       ({@link UpstreamUnavailableException});</li>
 *   <li>{@code 504} – a service behind the MFA doesn't respond in time
 *       ({@link UpstreamTimeoutException});</li>
 *   <li>the status of a Spring MVC error, such as {@code 400} for a missing request
 *       parameter;</li>
 *   <li>{@code 500} – any other exception: a failure inside the MFA itself, answered
 *       without internal details and logged.</li>
 * </ul>
 *
 * <p>Problems have no {@code type} member, which means {@code about:blank}
 * (RFC 9457 §3.1.1): the status says what kind of error it is, and the
 * {@code detail} says what went wrong. The {@code instance} is the path of the request.
 *
 * <p>Error answers of the microservice are not failures: the proxy controller
 * forwards them to the MFE as they are.
 *
 * <p>The handling applies only to the framework's own controllers, so the error
 * handling of a consuming application's controllers stays its own.
 * An application that wants another error format defines its own bean of this type.
 */
@RestControllerAdvice(assignableTypes = {
        MfeAdapterProxyController.class, AuthenticationController.class, SessionController.class},
        annotations = MfeAdapterErrors.class)
public class MfeAdapterExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(MfeAdapterExceptionHandler.class);

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex, HttpServletRequest request) {
        log.warn("Authentication failure: {}", ex.getMessage());
        return problem(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    @ExceptionHandler(MalformedRequestException.class)
    public ProblemDetail handleMalformedRequest(MalformedRequestException ex, HttpServletRequest request) {
        log.warn("{} while handling '{}'", ex.getMessage(), request.getRequestURI(), ex);
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(ValidationException.class)
    public ProblemDetail handleValidationException(ValidationException ex, HttpServletRequest request) {
        log.warn("Validation failure: {}", ex.getErrors());
        ProblemDetail problem = problem(HttpStatus.UNPROCESSABLE_CONTENT, "The request is not valid", request);
        problem.setProperty("errors", ex.getErrors().stream().map(error -> Map.of("detail", error)).toList());
        return problem;
    }

    @ExceptionHandler(UpstreamUnavailableException.class)
    public ProblemDetail handleUpstreamUnavailable(UpstreamUnavailableException ex, HttpServletRequest request) {
        log.warn("{} while handling '{}'", ex.getMessage(), request.getRequestURI(), ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request);
    }

    @ExceptionHandler(UpstreamTimeoutException.class)
    public ProblemDetail handleUpstreamTimeout(UpstreamTimeoutException ex, HttpServletRequest request) {
        log.warn("{} while handling '{}'", ex.getMessage(), request.getRequestURI(), ex);
        return problem(HttpStatus.GATEWAY_TIMEOUT, ex.getMessage(), request);
    }

    @ExceptionHandler(BadUpstreamResponseException.class)
    public ProblemDetail handleBadUpstreamResponse(BadUpstreamResponseException ex, HttpServletRequest request) {
        log.warn("{} while handling '{}'", ex.getMessage(), request.getRequestURI(), ex);
        return problem(HttpStatus.BAD_GATEWAY, ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleException(Exception ex, HttpServletRequest request) {
        if (ex instanceof org.springframework.web.ErrorResponse springError) {
            // A Spring MVC error, such as a missing request parameter, keeps its own problem
            ProblemDetail problem = springError.getBody();
            log.debug("Request to '{}' rejected: {}", request.getRequestURI(), problem.getDetail());
            problem.setInstance(URI.create(request.getRequestURI()));
            return problem;
        }
        log.error("Unexpected error handling request to '{}'", request.getRequestURI(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", request);
    }

    private static ProblemDetail problem(HttpStatus status, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }
}
