package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import org.springframework.http.HttpHeaders;

/**
 * SPI that decides how the inner token reaches the microservice.
 *
 * <p>The framework calls it for every forwarded request that has an inner
 * token, after the inbound headers are copied, so what it sets wins.
 * Without a {@code TokenRelay} the microservice receives no token.
 *
 * <p>The default, {@link BearerTokenRelay}, is active with
 * {@code mfe-adapter.security.token-relay.enabled=true}; a bean of this type
 * that the application defines replaces it.
 */
@FunctionalInterface
public interface TokenRelay {

    /**
     * Adds the token to the headers of the request to the microservice.
     *
     * @param outboundHeaders the headers of the forwarded request
     * @param innerToken      the inner token obtained by the token exchange
     */
    void relay(HttpHeaders outboundHeaders, InnerToken innerToken);
}
