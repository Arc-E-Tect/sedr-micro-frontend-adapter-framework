package com.arc_e_tect.book.sedr.mfeadapter.domain.exception;

/**
 * Thrown when the MFA cannot read the MFE's request, for example a body that isn't
 * well-formed in the media type its {@code Content-Type} names.
 *
 * <p>The MFA answers it with {@code 400 Bad Request} (RFC 9110, section 15.5.1).
 * A request that is well-formed but doesn't meet the contract is rejected by a
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator} instead,
 * with {@link ValidationException} and {@code 422}.
 */
public class MalformedRequestException extends MfeAdapterException {

    /**
     * @param detail what the MFE is told, such as {@code The request body is not well-formed JSON};
     *               it must not hold the request's content or the parser's message
     * @param cause  the failure to read the request, which is logged, not returned
     */
    public MalformedRequestException(String detail, Throwable cause) {
        super(detail, cause);
    }
}
