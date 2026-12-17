package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.RelayedToken;
import org.springframework.http.HttpHeaders;

/**
 * The default {@link TokenRelay}: the token as a Bearer token in the
 * {@code Authorization} header (RFC 6750, section 2.1).
 */
public class BearerTokenRelay implements TokenRelay {

    @Override
    public void relay(HttpHeaders outboundHeaders, RelayedToken token) {
        outboundHeaders.setBearerAuth(token.tokenValue());
    }
}
