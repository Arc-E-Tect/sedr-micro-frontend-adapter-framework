package com.arc_e_tect.book.sedr.mfeadapter.application.exception;

/**
 * Thrown when a service behind the MFA cannot be reached at all, for example
 * because the connection is refused, the host is unknown, or the connection is
 * closed before an answer arrives.
 *
 * <p>The MFA answers it with {@code 503 Service Unavailable}: the service cannot
 * respond in a meaningful way, so it is unavailable.
 */
public class UpstreamUnavailableException extends MfeAdapterException {

    /**
     * @param upstream the service that cannot be reached, such as {@code microservice}
     * @param cause    the failure to reach it
     */
    public UpstreamUnavailableException(String upstream, Throwable cause) {
        this(cause, "The " + upstream + " is unavailable");
    }

    UpstreamUnavailableException(Throwable cause, String message) {
        super(message, cause);
    }
}
