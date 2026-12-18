package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.resilience;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.RelayedToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;

import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A circuit breaker of Spring Cloud Circuit Breaker around the microservice call.
 *
 * <p>It counts as failures: a microservice that can't be reached or doesn't respond in time,
 * and answers with {@code 502}, {@code 503} or {@code 504}.
 * Other answers, {@code 500} included, and errors inside the MFA don't count, because they can
 * come from one bad request.
 * Every counted failure, and every call that the circuit breaker doesn't let through, goes to
 * the {@link FallbackStrategy}.
 */
public final class MicroserviceCircuitBreaker {

    private static final String MICROSERVICE = "microservice";
    private static final Set<Integer> FAILED_ANSWERS = Set.of(502, 503, 504);

    private final CircuitBreaker breaker;
    private final FallbackStrategy fallback;

    /**
     * @param breaker  the implementation's circuit breaker for the microservice
     * @param fallback the answer when there is no good one
     */
    public MicroserviceCircuitBreaker(CircuitBreaker breaker, FallbackStrategy fallback) {
        this.breaker = breaker;
        this.fallback = fallback;
    }

    /**
     * @param microservice the call to guard
     * @return the call, guarded by this circuit breaker
     */
    public MicroserviceClientPort around(MicroserviceClientPort microservice) {
        return (request, token) -> forward(microservice, request, token);
    }

    private ProxiedResponse forward(MicroserviceClientPort microservice, ProxiedRequest request, RelayedToken token) {
        AtomicBoolean called = new AtomicBoolean();
        Outcome outcome = breaker.run(() -> {
            called.set(true);
            Outcome result = call(microservice, request, token);
            if (result.response() != null && FAILED_ANSWERS.contains(result.response().getStatusCode())) {
                throw new FailedAnswer(result.response());
            }
            return result;
        }, failure -> new Outcome(fallback.fallback(request, failureOf(unwrapped(failure), called.get())), null));
        return outcome.get();
    }

    // Only what counts as a failure may leave the call as an exception, because the implementation counts those
    private static Outcome call(MicroserviceClientPort microservice, ProxiedRequest request, RelayedToken token) {
        try {
            return new Outcome(microservice.forward(request, token), null);
        } catch (UpstreamUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            return new Outcome(null, e);
        }
    }

    // An implementation that calls on another thread wraps the failure
    private static Throwable unwrapped(Throwable failure) {
        Throwable unwrapped = failure;
        while ((unwrapped instanceof ExecutionException || unwrapped instanceof CompletionException)
                && unwrapped.getCause() != null) {
            unwrapped = unwrapped.getCause();
        }
        return unwrapped;
    }

    private static MicroserviceFailure failureOf(Throwable failure, boolean called) {
        if (failure instanceof FailedAnswer answer) {
            return new MicroserviceFailure.FailedAnswer(answer.response);
        }
        if (failure instanceof UpstreamUnavailableException unavailable) {
            return new MicroserviceFailure.Unavailable(unavailable);
        }
        if (!called) {
            return new MicroserviceFailure.CircuitOpen(failure);
        }
        // The implementation gave up on a call that had started, for example after a time limit of its own
        return new MicroserviceFailure.Unavailable(failure instanceof TimeoutException
                ? new UpstreamTimeoutException(MICROSERVICE, failure)
                : new UpstreamUnavailableException(MICROSERVICE, failure));
    }

    private record Outcome(ProxiedResponse response, RuntimeException error) {

        ProxiedResponse get() {
            if (error != null) {
                throw error;
            }
            return response;
        }
    }

    // Carries an answer that counts as a failure through the implementation
    private static final class FailedAnswer extends RuntimeException {

        private final transient ProxiedResponse response;

        FailedAnswer(ProxiedResponse response) {
            super("The microservice answered " + response.getStatusCode(), null, false, false);
            this.response = response;
        }
    }
}
