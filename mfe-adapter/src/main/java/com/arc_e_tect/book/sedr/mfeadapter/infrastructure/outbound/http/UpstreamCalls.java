package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import io.netty.handler.timeout.TimeoutException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.function.Supplier;

/**
 * Translates the failures of an outbound {@code WebClient} call into the
 * framework's upstream exceptions.
 */
final class UpstreamCalls {

    private UpstreamCalls() {
    }

    /**
     * Runs an outbound call whose result isn't used.
     *
     * @param upstream the service called, such as {@code microservice}
     * @param call     the call
     * @throws UpstreamTimeoutException     when the service doesn't respond in time
     * @throws UpstreamUnavailableException when the service cannot be reached
     * @throws BadUpstreamResponseException when the service answers with an error status
     */
    static void run(String upstream, Runnable call) {
        call(upstream, () -> {
            call.run();
            return null;
        });
    }

    /**
     * Runs an outbound call whose result is used.
     *
     * @param upstream the service called, such as {@code microservice}
     * @param call     the call
     * @param <T>      the call's result
     * @return the call's result
     * @throws UpstreamTimeoutException     when the service doesn't respond in time
     * @throws UpstreamUnavailableException when the service cannot be reached
     * @throws BadUpstreamResponseException when the service answers with an error status
     */
    static <T> T call(String upstream, Supplier<T> call) {
        try {
            return call.get();
        } catch (WebClientRequestException | TimeoutException e) {
            // A timeout halfway through the answer isn't wrapped in a WebClientRequestException
            throw UpstreamFailures.isTimeout(e)
                    ? new UpstreamTimeoutException(upstream, e)
                    : new UpstreamUnavailableException(upstream, e);
        } catch (WebClientResponseException e) {
            throw new BadUpstreamResponseException(upstream, e);
        }
    }
}
