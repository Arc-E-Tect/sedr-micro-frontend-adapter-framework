package com.arc_e_tect.book.sedr.mfeadapter.domain.model;

import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;

/**
 * Domain model representing the user token obtained from the OIDC Provider.
 *
 * <p>The token is an opaque or JWT value returned by the identity provider
 * after successful authentication.  The MFA keeps it server-side, in the user's
 * session (hence {@link Serializable}), and presents it to SecService for swapping
 * into an inner token, or relays it to the microservice when it holds all roles itself.
 *
 * @param tokenValue   the raw token string (JWT or opaque)
 * @param expiresAt    expiry instant of the token; {@code null} when the provider doesn't say
 * @param subject      identity of the authenticated user
 * @param refreshToken the token that gets a new user token (RFC 6749, section 6);
 *                     {@code null} when there is none
 */
public record UserToken(String tokenValue, Instant expiresAt, String subject, String refreshToken)
        implements RelayedToken, Serializable {

    /** A user token that can't be refreshed. */
    public UserToken(String tokenValue, Instant expiresAt, String subject) {
        this(tokenValue, expiresAt, subject, null);
    }

    /**
     * Returns {@code true} when the token has expired.
     */
    public boolean isExpired() {
        return expiresWithin(Duration.ZERO);
    }

    /**
     * Returns {@code true} when the token has expired, or will within this time.
     * Always {@code false} when its expiry is unknown.
     */
    public boolean expiresWithin(Duration time) {
        return expiresAt != null && Instant.now().plus(time).isAfter(expiresAt);
    }
}
