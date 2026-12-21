package com.arc_e_tect.book.sedr.mfeadapter.domain.exception;

/**
 * Thrown when a service the MFA depends on for its own work, such as the
 * authorization service or the OIDC provider, answers with an error status or
 * with a body the MFA cannot use, or when the MFA's own code cannot use the
 * microservice's answer, such as a response transformer that gets a body that
 * isn't well-formed in its media type.
 *
 * <p>The MFA answers it with {@code 502 Bad Gateway}.
 * Error answers of the microservice are not reported this way: the MFA forwards
 * them to the MFE as they are.
 */
public class BadUpstreamResponseException extends MfeAdapterException {

    /**
     * @param upstream the service that answered, such as {@code authorization service}
     * @param cause    the error answer, or {@code null} when the answer was unusable
     */
    public BadUpstreamResponseException(String upstream, Throwable cause) {
        super("The " + upstream + " returned an unusable response", cause);
    }
}
