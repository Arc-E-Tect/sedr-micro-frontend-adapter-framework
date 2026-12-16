package com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;

/**
 * Primary port – the user's login and logout at the OIDC Provider.
 *
 * <p>After the user authenticates at the OIDC Provider, the OIDC Provider redirects
 * to the MFA callback URL with an authorization code.
 * This use case exchanges the code for a user token.
 * The web adapter keeps that token in the user's session and hands it back at logout.
 */
public interface AuthenticateUserUseCase {

    /**
     * Exchange an OAuth2 authorization code for a user token.
     *
     * @param authorizationCode the code received from the OIDC Provider
     * @param redirectUri       the redirect URI that was originally sent to the OIDC Provider
     * @return the token of the authenticated user
     */
    UserToken authenticate(String authorizationCode, String redirectUri);

    /**
     * Revoke the user token at the OIDC Provider (logout).
     *
     * @param userToken the token kept in the user's session
     */
    void logout(UserToken userToken);
}
