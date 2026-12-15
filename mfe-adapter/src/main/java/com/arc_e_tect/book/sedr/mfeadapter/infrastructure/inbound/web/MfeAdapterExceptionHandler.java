package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.ValidationException;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

/**
 * The framework's error handling: answers every failure of the framework's
 * controllers with an {@link ErrorResponse}.
 *
 * <ul>
 *   <li>{@code 401} – the request has no valid session ({@link AuthenticationException});</li>
 *   <li>{@code 422} – a request validator rejected the request ({@link ValidationException});</li>
 *   <li>{@code 502} – a service the MFA depends on answered with an error status or an
 *       unusable body ({@link BadUpstreamResponseException});</li>
 *   <li>{@code 503} – a service behind the MFA cannot be reached
 *       ({@link UpstreamUnavailableException});</li>
 *   <li>the status of a Spring MVC error, such as {@code 400} for a missing request
 *       parameter;</li>
 *   <li>{@code 500} – any other exception: a failure inside the MFA itself, answered
 *       without internal details and logged.</li>
 * </ul>
 *
 * <p>Error answers of the microservice are not failures: the proxy controller
 * forwards them to the MFE as they are.
 *
 * <p>The handling applies only to the framework's own controllers, so the error
 * handling of a consuming application's controllers stays its own.
 */
@RestControllerAdvice(assignableTypes = {MfeAdapterProxyController.class, AuthenticationController.class})
public class MfeAdapterExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(MfeAdapterExceptionHandler.class);

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthenticationException(
            AuthenticationException ex, HttpServletRequest request) {
        log.warn("Authentication failure: {}", ex.getMessage());
        return answer(HttpStatus.UNAUTHORIZED, "unauthorized", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            ValidationException ex, HttpServletRequest request) {
        log.warn("Validation failure: {}", ex.getErrors());
        return answer(HttpStatus.UNPROCESSABLE_CONTENT, "unprocessable_entity", ex.getErrors(), request);
    }

    @ExceptionHandler(UpstreamUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleUpstreamUnavailable(
            UpstreamUnavailableException ex, HttpServletRequest request) {
        log.warn("{} while handling '{}'", ex.getMessage(), request.getRequestURI(), ex);
        return answer(HttpStatus.SERVICE_UNAVAILABLE, "service_unavailable", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(BadUpstreamResponseException.class)
    public ResponseEntity<ErrorResponse> handleBadUpstreamResponse(
            BadUpstreamResponseException ex, HttpServletRequest request) {
        log.warn("{} while handling '{}'", ex.getMessage(), request.getRequestURI(), ex);
        return answer(HttpStatus.BAD_GATEWAY, "bad_gateway", List.of(ex.getMessage()), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception ex, HttpServletRequest request) {
        if (ex instanceof org.springframework.web.ErrorResponse springError) {
            // A Spring MVC error, such as a missing request parameter, keeps its status
            HttpStatus status = HttpStatus.valueOf(springError.getStatusCode().value());
            String detail = springError.getBody().getDetail();
            log.debug("Request to '{}' rejected: {}", request.getRequestURI(), detail);
            return answer(status, status.name().toLowerCase(), List.of(detail), request);
        }
        log.error("Unexpected error handling request to '{}'", request.getRequestURI(), ex);
        return answer(HttpStatus.INTERNAL_SERVER_ERROR, "internal_server_error", List.of("An unexpected error occurred"), request);
    }

    private static ResponseEntity<ErrorResponse> answer(HttpStatus status, String error, List<String> messages,
                                                        HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), error, messages, request.getRequestURI()));
    }
}
