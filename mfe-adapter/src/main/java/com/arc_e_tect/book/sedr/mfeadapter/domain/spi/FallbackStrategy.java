package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;

/**
 * The answer for the MFE when the circuit breaker around the microservice doesn't get a good
 * one: the circuit is open, the microservice can't be reached or doesn't respond in time, or it
 * answers {@code 502}, {@code 503} or {@code 504}.
 *
 * <p>Used only with {@code mfe-adapter.microservice.circuit-breaker.enabled=true}.
 * A bean of this type replaces the {@link DefaultFallbackStrategy}, for example to answer reads
 * from a cache.
 */
@FunctionalInterface
public interface FallbackStrategy {

    /**
     * @param request the request for the microservice
     * @param failure why there is no good answer
     * @return the answer for the MFE
     * @throws com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException
     *         to answer with a problem detail instead: {@code 503}, or {@code 504} for an
     *         {@link com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException}
     */
    ProxiedResponse fallback(ProxiedRequest request, MicroserviceFailure failure);
}
