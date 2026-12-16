package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Application service for the user's login and logout at the OIDC Provider.
 * The session that keeps the user token in between belongs to the web adapter.
 */
public class AuthenticationApplicationService implements AuthenticateUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationApplicationService.class);

    private final IdentityProviderPort identityProvider;

    public AuthenticationApplicationService(IdentityProviderPort identityProvider) {
        this.identityProvider = identityProvider;
    }

    @Override
    public UserToken authenticate(String authorizationCode, String redirectUri) {
        log.debug("Authenticating via OAuth2 authorization code flow");
        UserToken userToken = identityProvider.exchangeCodeForToken(authorizationCode, redirectUri);
        log.info("Subject '{}' authenticated", userToken.subject());
        return userToken;
    }

    @Override
    public void logout(UserToken userToken) {
        identityProvider.revokeToken(userToken);
        log.info("User token of subject '{}' revoked", userToken.subject());
    }
}
