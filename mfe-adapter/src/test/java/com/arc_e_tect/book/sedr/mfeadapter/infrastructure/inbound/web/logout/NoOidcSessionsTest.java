package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.oidc.authentication.logout.OidcLogoutToken;
import org.springframework.security.oauth2.client.oidc.session.OidcSessionInformation;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The registry for Spring Security's own back-channel logout, which the MFA doesn't use: the sessions
 * are in Spring Session's store, and a registry that kept them would only grow.
 */
@DisplayName("NoOidcSessions")
class NoOidcSessionsTest {

    private static final Instant NOW = Instant.now();

    @Test
    @DisplayName("keeps no session: one it was given is not found, by its id or by a logout token")
    void keepsNoSession() {
        NoOidcSessions registry = new NoOidcSessions();
        OidcIdToken idToken = new OidcIdToken("id-1", NOW, NOW.plusSeconds(300),
                Map.of("sub", "jdoe", "sid", "provider-session-1"));

        registry.saveSessionInformation(
                new OidcSessionInformation("session-1", Map.of(), new DefaultOidcUser(List.of(), idToken)));

        assertThat(registry.removeSessionInformation("session-1")).isNull();
        assertThat(registry.removeSessionInformation(OidcLogoutToken.withTokenValue("logout-token")
                .issuer("https://idp.example.com")
                .audience(List.of("mfa"))
                .issuedAt(NOW)
                .jti("jti-1")
                .events(Map.of("http://schemas.openid.net/event/backchannel-logout", Map.of()))
                .subject("jdoe")
                .sessionId("provider-session-1")
                .build())).isEmpty();
    }
}
