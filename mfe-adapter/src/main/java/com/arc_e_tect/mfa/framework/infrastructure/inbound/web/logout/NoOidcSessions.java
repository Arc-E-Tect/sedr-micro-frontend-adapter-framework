package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import org.springframework.security.oauth2.client.oidc.authentication.logout.OidcLogoutToken;
import org.springframework.security.oauth2.client.oidc.session.OidcSessionInformation;
import org.springframework.security.oauth2.client.oidc.session.OidcSessionRegistry;

import java.util.List;

/**
 * Keeps no sessions: the back-channel logout finds them in Spring Session's store.
 * Spring Security's own registry would keep one for every login, and forget it only on a
 * session event, which a store such as the JDBC one doesn't publish.
 */
class NoOidcSessions implements OidcSessionRegistry {

    @Override
    public void saveSessionInformation(OidcSessionInformation info) {
        // Nothing to keep
    }

    @Override
    public OidcSessionInformation removeSessionInformation(String clientSessionId) {
        return null;
    }

    @Override
    public Iterable<OidcSessionInformation> removeSessionInformation(OidcLogoutToken logoutToken) {
        return List.of();
    }
}
