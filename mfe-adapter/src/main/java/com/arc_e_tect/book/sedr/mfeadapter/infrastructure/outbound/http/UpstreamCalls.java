package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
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
     * Runs an outbound call.
     *
     * @param upstream the service called, such as {@code microservice}
     * @param call     the call
     * @param <T>      the call's result
     * @return the call's result
     * @throws UpstreamUnavailableException when the service cannot be reached
     * @throws BadUpstreamResponseException when the service answers with an error status
     */
    static <T> T call(String upstream, Supplier<T> call) {
        try {
            return call.get();
        } catch (WebClientRequestException e) {
            throw new UpstreamUnavailableException(upstream, e);
        } catch (WebClientResponseException e) {
            throw new BadUpstreamResponseException(upstream, e);
        }
    }
}
