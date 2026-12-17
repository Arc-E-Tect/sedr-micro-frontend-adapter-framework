package com.arc_e_tect.book.sedr.mfeadapter.application.exception;

/**
 * Thrown when a service behind the MFA doesn't respond in time: it doesn't accept the
 * connection, or doesn't send its answer, before the timeout.
 *
 * <p>The MFA answers it with {@code 504 Gateway Timeout}. The service may have handled the
 * request all the same.
 */
public class UpstreamTimeoutException extends UpstreamUnavailableException {

    /**
     * @param upstream the service that didn't respond in time, such as {@code microservice}
     * @param cause    the timeout
     */
    public UpstreamTimeoutException(String upstream, Throwable cause) {
        super(cause, "The " + upstream + " did not respond in time");
    }
}
