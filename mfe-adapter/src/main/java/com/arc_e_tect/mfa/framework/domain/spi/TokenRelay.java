package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.RelayedToken;

/**
 * SPI that decides how the user's token reaches the microservice.
 *
 * <p>The token is an {@link com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken},
 * or, with {@code mfe-adapter.security.token-relay.token=user}, the
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken} itself.
 *
 * <p>The framework calls it for every forwarded request that has such a
 * token, after the inbound headers are copied, so what it sets wins.
 * Without a {@code TokenRelay} the microservice receives no token.
 *
 * <p>The default, {@link BearerTokenRelay}, is active with
 * {@code mfe-adapter.security.token-relay.enabled=true}; a bean of this type
 * that the application defines replaces it.
 * The switch decides for that bean too: while it is off, the framework calls no relay.
 */
@FunctionalInterface
public interface TokenRelay {

    /**
     * Adds the token to the headers of the request to the microservice.
     *
     * @param outboundHeaders the headers of the forwarded request
     * @param token           the token for the microservice
     */
    void relay(OutboundHeaders outboundHeaders, RelayedToken token);
}
