package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BearerTokenRelay")
class BearerTokenRelayTest {

    private final BearerTokenRelay relay = new BearerTokenRelay();

    @Test
    @DisplayName("sets the inner token as a Bearer token in the Authorization header (RFC 6750)")
    void relay_setsBearerToken() {
        HttpHeaders headers = new HttpHeaders();

        relay.relay(headers, new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300)));

        assertThat(headers.get(HttpHeaders.AUTHORIZATION)).containsExactly("Bearer tok-xyz");
    }

    @Test
    @DisplayName("sets a user token the same way, and nothing else of it")
    void relay_setsUserTokenAsBearerToken() {
        HttpHeaders headers = new HttpHeaders();

        relay.relay(headers, new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe", "a-refresh-token"));

        assertThat(headers.get(HttpHeaders.AUTHORIZATION)).containsExactly("Bearer user-token");
        assertThat(headers.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("replaces an Authorization header that is already there")
    void relay_replacesExistingAuthorization() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");

        relay.relay(headers, new InnerToken("tok-xyz", Map.of(), Instant.now().plusSeconds(300)));

        assertThat(headers.get(HttpHeaders.AUTHORIZATION)).containsExactly("Bearer tok-xyz");
    }
}
