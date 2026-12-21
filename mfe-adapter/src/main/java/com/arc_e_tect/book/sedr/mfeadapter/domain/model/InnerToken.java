package com.arc_e_tect.book.sedr.mfeadapter.domain.model;

import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Domain model representing the inner token issued by the Authorization Service.
 *
 * <p>The inner token carries RBAC and ABAC information as standard JWT
 * claims.  It is attached to outbound requests from the MFA to the
 * associated microservice.
 * It is kept in the user's session until shortly before it expires, so the values of
 * its claims must be {@link Serializable} too.
 *
 * @param tokenValue  the signed JWT string
 * @param claims      decoded claims map (role assignments, attributes, etc.), checked by whoever creates the token
 * @param expiresAt   expiry instant of this token; {@code null} when nobody says, and then the token isn't reused
 */
public record InnerToken(String tokenValue, Map<String, Object> claims, Instant expiresAt)
        implements RelayedToken, Serializable {

    /**
     * Returns {@code true} when the inner token has expired.
     * Also {@code true} when its expiry is unknown: like the framework, which then doesn't reuse it.
     */
    public boolean isExpired() {
        return expiresWithin(Duration.ZERO);
    }

    /**
     * Returns {@code true} when the inner token has expired, or may within this time.
     */
    public boolean expiresWithin(Duration time) {
        return expiresAt == null || Instant.now().plus(time).isAfter(expiresAt);
    }

    /**
     * Convenience accessor – returns the value of a single claim, or
     * {@code null} when the claim is absent.
     */
    public Object getClaim(String name) {
        return claims.get(name);
    }
}
