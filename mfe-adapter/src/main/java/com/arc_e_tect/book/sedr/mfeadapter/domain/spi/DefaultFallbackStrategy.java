package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;

/**
 * The framework's {@link FallbackStrategy}: an open circuit is {@code 503 The microservice is
 * unavailable}, and every other failure gets the answer it gets without a circuit breaker.
 *
 * <p>A fallback of the MFA's own can hand it the failures that it doesn't handle itself.
 */
public class DefaultFallbackStrategy implements FallbackStrategy {

    @Override
    public ProxiedResponse fallback(ProxiedRequest request, MicroserviceFailure failure) {
        return switch (failure) {
            case MicroserviceFailure.CircuitOpen open ->
                    throw new UpstreamUnavailableException("microservice", open.reason());
            case MicroserviceFailure.Unavailable unavailable -> throw unavailable.cause();
            case MicroserviceFailure.FailedAnswer failed -> failed.response();
        };
    }
}
