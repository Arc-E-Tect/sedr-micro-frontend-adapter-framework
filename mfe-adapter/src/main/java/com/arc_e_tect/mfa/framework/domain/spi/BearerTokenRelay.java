package com.arc_e_tect.mfa.framework.domain.spi;

import com.arc_e_tect.mfa.framework.domain.model.RelayedToken;

/**
 * The default {@link TokenRelay}: the token as a Bearer token in the
 * {@code Authorization} header (RFC 6750, section 2.1).
 */
public class BearerTokenRelay implements TokenRelay {

    @Override
    public void relay(OutboundHeaders outboundHeaders, RelayedToken token) {
        outboundHeaders.set("Authorization", "Bearer " + token.tokenValue());
    }
}
