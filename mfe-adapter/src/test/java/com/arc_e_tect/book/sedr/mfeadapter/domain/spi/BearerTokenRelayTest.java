package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BearerTokenRelay")
class BearerTokenRelayTest {

    private final BearerTokenRelay relay = new BearerTokenRelay();

    // What the relay sets; that a header it sets replaces the one already there is the adapter's part
    private final Map<String, String> headers = new LinkedHashMap<>();

    @Test
    @DisplayName("sets the inner token as a Bearer token in the Authorization header (RFC 6750)")
    void relay_setsBearerToken() {
        relay.relay(headers::put, new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300)));

        assertThat(headers).containsExactly(Map.entry("Authorization", "Bearer tok-xyz"));
    }

    @Test
    @DisplayName("sets a user token the same way, and nothing else of it")
    void relay_setsUserTokenAsBearerToken() {
        relay.relay(headers::put, new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe", "a-refresh-token"));

        assertThat(headers).containsExactly(Map.entry("Authorization", "Bearer user-token"));
    }
}
