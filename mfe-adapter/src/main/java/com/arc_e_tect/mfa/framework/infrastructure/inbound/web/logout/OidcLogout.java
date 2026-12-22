package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

/**
 * The logout, as a part of the security filter chain.
 *
 * <p>{@code POST /auth/logout}, with the CSRF token, revokes the user's tokens at the identity
 * provider (RFC 7009) and ends the session, also when the revocation fails.
 * It answers {@code 204 No Content}, or, with OpenID Connect RP-Initiated Logout 1.0 on,
 * {@code 302 Found} to the identity provider's {@code end_session_endpoint}, with the ID token
 * ({@code id_token_hint}) and the page after the logout ({@code post_logout_redirect_uri}).
 * Without a session, or when the provider has no {@code end_session_endpoint}, it sends the
 * browser straight to that page.
 *
 * <p>With OpenID Connect Back-Channel Logout 1.0 on, the identity provider ends the MFA's sessions
 * of a user with a logout token, at {@code POST /logout/connect/back-channel/{registrationId}}.
 * Spring Security validates the token, with the keys of the provider's {@code jwks_uri}; the
 * sessions end in Spring Session's store.
 *
 * <p>The framework's chain applies it with login on; an MFA's own chain can apply it with
 * {@link #applyTo}.
 */
public class OidcLogout {

    private final ClientRegistrationRepository clientRegistrations;
    private final LogoutUserUseCase logoutUserUseCase;
    private final String postLogoutRedirectUri;
    private final FindByIndexNameSessionRepository<? extends Session> backChannelSessions;

    /**
     * @param clientRegistrations   the login's client, with the identity provider's endpoints
     * @param logoutUserUseCase     the revocation of the user's tokens
     * @param postLogoutRedirectUri the page after the logout at the identity provider, an absolute
     *                              http(s) address; {@code null} without RP-Initiated Logout
     * @param backChannelSessions   the store whose sessions a logout token ends; {@code null} without
     *                              Back-Channel Logout
     */
    public OidcLogout(ClientRegistrationRepository clientRegistrations, LogoutUserUseCase logoutUserUseCase,
                      String postLogoutRedirectUri,
                      FindByIndexNameSessionRepository<? extends Session> backChannelSessions) {
        this.clientRegistrations = clientRegistrations;
        this.logoutUserUseCase = logoutUserUseCase;
        this.postLogoutRedirectUri = postLogoutRedirectUri;
        this.backChannelSessions = backChannelSessions;
    }

    /**
     * Adds the logout to a chain.
     *
     * @param http the chain's builder
     */
    public void applyTo(HttpSecurity http) {
        http.logout(logout -> logout
                // POST only, also in a chain without CSRF protection, where Spring Security would take any method
                .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/auth/logout"))
                // Before Spring Security's own handlers, which end the session
                .addLogoutHandler(new RevokingLogoutHandler(logoutUserUseCase))
                .logoutSuccessHandler(afterLogout()));

        if (backChannelSessions != null) {
            http.oidcLogout(oidcLogout -> oidcLogout
                    .clientRegistrationRepository(clientRegistrations)
                    // The sessions are in Spring Session's store, which the handler searches
                    .oidcSessionRegistry(new NoOidcSessions())
                    .backChannel(backChannel -> backChannel
                            .logoutHandler(new BackChannelSessionLogoutHandler(backChannelSessions))));
        }
    }

    private LogoutSuccessHandler afterLogout() {
        if (postLogoutRedirectUri == null) {
            return new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT);
        }
        OidcClientInitiatedLogoutSuccessHandler providerLogout =
                new OidcClientInitiatedLogoutSuccessHandler(clientRegistrations);
        providerLogout.setPostLogoutRedirectUri(postLogoutRedirectUri);
        // Without a session, or without the provider's end_session_endpoint
        providerLogout.setDefaultTargetUrl(postLogoutRedirectUri);
        return providerLogout;
    }
}
