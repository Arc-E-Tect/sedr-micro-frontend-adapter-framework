package com.arc_e_tect.book.sedr.mfeadapter.domain.model;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;

/**
 * Why the circuit breaker around the microservice hands a request to the
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy}.
 */
public sealed interface MicroserviceFailure {

    /**
     * The circuit breaker didn't call the microservice, because the circuit is open, or because
     * the implementation refused the call for another reason, such as a full bulkhead.
     *
     * @param reason the implementation's reason
     */
    record CircuitOpen(Throwable reason) implements MicroserviceFailure {
    }

    /**
     * The microservice can't be reached, or doesn't respond in time: then the cause is an
     * {@link UpstreamTimeoutException}.
     *
     * @param cause the failure
     */
    record Unavailable(UpstreamUnavailableException cause) implements MicroserviceFailure {
    }

    /**
     * The microservice answered {@code 502}, {@code 503} or {@code 504}: it, or something behind
     * it, is overloaded or down.
     *
     * @param response the microservice's answer
     */
    record FailedAnswer(ProxiedResponse response) implements MicroserviceFailure {
    }
}
