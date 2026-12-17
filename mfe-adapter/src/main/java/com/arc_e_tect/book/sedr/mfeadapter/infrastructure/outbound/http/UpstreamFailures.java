package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.MfeAdapterException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import io.netty.channel.ConnectTimeoutException;
import io.netty.handler.timeout.TimeoutException;
import org.springframework.core.NestedExceptionUtils;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.stream.Stream;

/**
 * Tells what went wrong in a call to a service behind the MFA, from the failure that an
 * HTTP client or Spring Security reports.
 */
public final class UpstreamFailures {

    private UpstreamFailures() {
    }

    /**
     * Translates the failure of a call into the framework's upstream exceptions.
     *
     * @param upstream the service called, such as {@code authorization service}
     * @param failure  the failure
     * @return an {@link UpstreamTimeoutException} when the service didn't respond in time, an
     *         {@link UpstreamUnavailableException} when it can't be reached, and a
     *         {@link BadUpstreamResponseException} when its answer is of no use
     */
    public static MfeAdapterException of(String upstream, Throwable failure) {
        if (isTimeout(failure)) {
            return new UpstreamTimeoutException(upstream, failure);
        }
        return NestedExceptionUtils.getMostSpecificCause(failure) instanceof IOException
                ? new UpstreamUnavailableException(upstream, failure)
                : new BadUpstreamResponseException(upstream, failure);
    }

    /**
     * Recognises the timeouts of Reactor Netty, which the MFA uses, and of the JDK's client,
     * which Spring Security uses for its own calls.
     *
     * @param failure the failure of a call
     * @return whether the service didn't accept the connection, or didn't answer, in time
     */
    public static boolean isTimeout(Throwable failure) {
        return Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
                .anyMatch(cause -> cause instanceof ConnectTimeoutException
                        || cause instanceof TimeoutException
                        || cause instanceof SocketTimeoutException);
    }
}
