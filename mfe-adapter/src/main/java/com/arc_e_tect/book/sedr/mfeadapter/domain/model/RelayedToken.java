package com.arc_e_tect.book.sedr.mfeadapter.domain.model;

/**
 * The token that the microservice gets with a request: the {@link InnerToken}, or the
 * {@link UserToken} itself in an MFA without an Authorization Service.
 */
public interface RelayedToken {

    /** The token as it is sent: a JWT, or an opaque value. */
    String tokenValue();
}
