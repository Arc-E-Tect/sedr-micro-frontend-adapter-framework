package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy;

/**
 * Immutable value object that holds the result of version extraction from an
 * inbound request path.
 *
 * @param version      the extracted API version string (e.g. {@code "1"}, {@code "2"})
 * @param strippedPath the request path with the version prefix (and any channel segment)
 *                     removed, ready to be forwarded to the microservice
 * @param channel      the frontend channel (e.g. {@code "web"}), or {@code null} if none
 */
public record VersionedPath(String version, String strippedPath, String channel) {

    /** A version without a channel. */
    public VersionedPath(String version, String strippedPath) {
        this(version, strippedPath, null);
    }
}
