package com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;

/**
 * Secondary port – a new user token from the OIDC Provider, with the refresh token of
 * the current one.
 */
public interface UserTokenRefreshPort {

    /**
     * Gets a new user token.
     *
     * @param userToken the current token, which has a refresh token
     * @return the new token, with the refresh token to use next time
     * @throws AuthenticationException when the provider no longer accepts the refresh token,
     *                                 so the user has to log in again
     */
    UserToken refresh(UserToken userToken);
}
