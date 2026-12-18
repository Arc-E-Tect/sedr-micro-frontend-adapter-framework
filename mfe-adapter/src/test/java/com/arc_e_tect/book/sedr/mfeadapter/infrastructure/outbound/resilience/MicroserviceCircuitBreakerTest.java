package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.resilience;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.DefaultFallbackStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;

import java.net.ConnectException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The circuit breaker around the microservice call, with a stand-in for the circuit-breaker
 * implementation, so that every way in which an implementation can hand over a failure is covered.
 */
@DisplayName("The circuit breaker around the microservice")
class MicroserviceCircuitBreakerTest {

    private static final ProxiedRequest REQUEST = ProxiedRequest.builder()
            .method("GET").path("/v1/familyties/lastnames/Smith").headers(Map.of()).body(new byte[0]).build();
    private static final UpstreamUnavailableException UNREACHABLE =
            new UpstreamUnavailableException("microservice", new ConnectException("Connection refused"));

    private final Implementation implementation = new Implementation();
    private final RecordingFallback fallback = new RecordingFallback(new DefaultFallbackStrategy());

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {200, 404, 409, 500})
    @DisplayName("forwards the microservice's answer unchanged, and doesn't count it as a failure:")
    void forwardsAnswer(int status) {
        ProxiedResponse answer = answer(status);

        assertThat(forward(request -> answer)).isSameAs(answer);

        assertThat(implementation.failures).isEmpty();
        assertThat(fallback.failures).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {502, 503, 504})
    @DisplayName("counts an answer that says the microservice is overloaded or down, and gives it to the fallback:")
    void countsFailedAnswer(int status) {
        ProxiedResponse answer = answer(status);

        assertThat(forward(request -> answer)).isSameAs(answer);

        assertThat(implementation.failures).hasSize(1);
        assertThat(fallback.failures).containsExactly(new MicroserviceFailure.FailedAnswer(answer));
    }

    @Test
    @DisplayName("counts a microservice that can't be reached, and gives the failure to the fallback")
    void unreachable() {
        assertThatThrownBy(() -> forward(request -> {
            throw UNREACHABLE;
        })).isSameAs(UNREACHABLE);

        assertThat(implementation.failures).hasSize(1);
        assertThat(fallback.failures).containsExactly(new MicroserviceFailure.Unavailable(UNREACHABLE));
    }

    @Test
    @DisplayName("counts a microservice that doesn't respond in time, and gives the failure to the fallback")
    void timeout() {
        UpstreamTimeoutException tooLate = new UpstreamTimeoutException("microservice", new RuntimeException());

        assertThatThrownBy(() -> forward(request -> {
            throw tooLate;
        })).isSameAs(tooLate);

        assertThat(fallback.failures).containsExactly(new MicroserviceFailure.Unavailable(tooLate));
    }

    @Test
    @DisplayName("doesn't count an error inside the MFA, and doesn't give it to the fallback")
    void errorInsideTheMfa() {
        IllegalStateException bug = new IllegalStateException("a routing strategy's bug");

        assertThatThrownBy(() -> forward(request -> {
            throw bug;
        })).isSameAs(bug);

        assertThat(implementation.failures).isEmpty();
        assertThat(fallback.failures).isEmpty();
    }

    @Test
    @DisplayName("doesn't call the microservice when the circuit is open, and answers 503 by default")
    void circuitOpen() {
        RuntimeException open = new RuntimeException("CircuitBreaker 'microservice' is OPEN");
        implementation.refuses(open);
        List<ProxiedRequest> calls = new ArrayList<>();

        assertThatThrownBy(() -> forward(request -> {
            calls.add(request);
            return answer(200);
        }))
                .isInstanceOf(UpstreamUnavailableException.class)
                .isNotInstanceOf(UpstreamTimeoutException.class)
                .hasMessage("The microservice is unavailable")
                .hasCause(open);

        assertThat(calls).isEmpty();
        assertThat(fallback.failures).containsExactly(new MicroserviceFailure.CircuitOpen(open));
    }

    @Test
    @DisplayName("gives the fallback the MFE's request")
    void request() {
        forward(request -> answer(503));

        assertThat(fallback.requests).containsExactly(REQUEST);
    }

    @Test
    @DisplayName("answers with what a fallback of the MFA's own returns")
    void ownFallback() {
        ProxiedResponse cached = answer(200);
        MicroserviceClientPort guarded = new MicroserviceCircuitBreaker(implementation, (request, failure) -> cached)
                .around((request, token) -> {
                    throw UNREACHABLE;
                });

        assertThat(guarded.forward(REQUEST, null)).isSameAs(cached);
    }

    @Nested
    @DisplayName("takes the failure from what the implementation hands over:")
    class FromTheImplementation {

        @Test
        @DisplayName("a failure wrapped by a call on another thread")
        void wrapped() {
            implementation.wrapsFailures();

            assertThatThrownBy(() -> forward(request -> {
                throw UNREACHABLE;
            })).isSameAs(UNREACHABLE);

            assertThat(fallback.failures).containsExactly(new MicroserviceFailure.Unavailable(UNREACHABLE));
        }

        @Test
        @DisplayName("a timeout of its own, after the call has started, as a microservice that doesn't respond in time")
        void ownTimeout() {
            TimeoutException ownTimeout = new TimeoutException("TimeLimiter 'microservice' recorded a timeout");
            implementation.failsAfterTheCall(ownTimeout);

            assertThatThrownBy(() -> forward(request -> answer(200)))
                    .isInstanceOf(UpstreamTimeoutException.class)
                    .hasMessage("The microservice did not respond in time")
                    .hasCause(ownTimeout);
        }

        @Test
        @DisplayName("another failure of its own, after the call has started, as a microservice that is unavailable")
        void ownFailure() {
            RuntimeException ownFailure = new RuntimeException("interrupted");
            implementation.failsAfterTheCall(ownFailure);

            assertThatThrownBy(() -> forward(request -> answer(200)))
                    .isInstanceOf(UpstreamUnavailableException.class)
                    .isNotInstanceOf(UpstreamTimeoutException.class)
                    .hasMessage("The microservice is unavailable")
                    .hasCause(ownFailure);
        }
    }

    private ProxiedResponse forward(Function<ProxiedRequest, ProxiedResponse> microservice) {
        return new MicroserviceCircuitBreaker(implementation, fallback)
                .around((request, token) -> microservice.apply(request))
                .forward(REQUEST, null);
    }

    private static ProxiedResponse answer(int status) {
        return ProxiedResponse.builder().statusCode(status).headers(Map.of()).body(new byte[0]).build();
    }

    /**
     * A circuit-breaker implementation that counts what the call throws as a failure, as
     * Resilience4j does by default, and hands every failure to the fallback.
     */
    private static final class Implementation implements CircuitBreaker {

        private final List<Throwable> failures = new ArrayList<>();
        private Throwable refusal;
        private Throwable afterTheCall;
        private boolean wrapsFailures;

        void refuses(Throwable refusal) {
            this.refusal = refusal;
        }

        void failsAfterTheCall(Throwable failure) {
            this.afterTheCall = failure;
        }

        void wrapsFailures() {
            this.wrapsFailures = true;
        }

        @Override
        public <T> T run(Supplier<T> toRun, Function<Throwable, T> fallback) {
            if (refusal != null) {
                return fallback.apply(refusal);
            }
            try {
                T result = toRun.get();
                if (afterTheCall != null) {
                    return fallback.apply(afterTheCall);
                }
                return result;
            } catch (RuntimeException e) {
                failures.add(e);
                return fallback.apply(wrapsFailures ? new ExecutionException(e) : e);
            }
        }
    }

    private static final class RecordingFallback implements FallbackStrategy {

        private final FallbackStrategy delegate;
        private final List<ProxiedRequest> requests = new ArrayList<>();
        private final List<MicroserviceFailure> failures = new ArrayList<>();

        RecordingFallback(FallbackStrategy delegate) {
            this.delegate = delegate;
        }

        @Override
        public ProxiedResponse fallback(ProxiedRequest request, MicroserviceFailure failure) {
            requests.add(request);
            failures.add(failure);
            return delegate.fallback(request, failure);
        }
    }
}
