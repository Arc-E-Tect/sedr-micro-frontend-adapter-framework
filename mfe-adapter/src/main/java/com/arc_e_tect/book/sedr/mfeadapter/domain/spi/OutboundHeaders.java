package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

/**
 * The headers of the request that the framework forwards to the microservice,
 * as a {@link TokenRelay} sees them.
 */
@FunctionalInterface
public interface OutboundHeaders {

    /**
     * Sets a header, replacing any value it has, such as one copied from the inbound request.
     *
     * @param name  the header's name
     * @param value its value
     */
    void set(String name, String value);
}
