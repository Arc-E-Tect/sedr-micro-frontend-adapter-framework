package com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.RelayedToken;

/**
 * Secondary port – outbound HTTP client for the associated microservice.
 *
 * <p>The adapter implementation uses a mTLS-enabled {@code WebClient} to
 * forward requests, and gives the token to a
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay}.
 */
public interface MicroserviceClientPort {

    /**
     * Forward the request to the microservice and return its response.
     *
     * <p>Every answer of the microservice is returned, whatever its status: an
     * error answer, such as {@code 404} or {@code 409}, is a response for the MFE,
     * not a failure.
     *
     * @param request the (optionally transformed) request to forward
     * @param token   the token for the microservice: the inner token, or the user token
     *                itself; {@code null} when there is none
     * @return the raw response from the microservice, with its status, body and forwardable headers
     * @throws com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException
     *         when the microservice cannot be reached
     */
    ProxiedResponse forward(ProxiedRequest request, RelayedToken token);
}
