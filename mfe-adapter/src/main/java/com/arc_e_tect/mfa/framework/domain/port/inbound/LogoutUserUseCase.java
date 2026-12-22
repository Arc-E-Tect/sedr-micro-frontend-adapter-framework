package com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;

/**
 * Primary port – the user's logout.
 *
 * <p>The web adapter keeps the user token in the user's session, hands it over
 * here at logout, and ends the session afterwards, also when this fails.
 */
public interface LogoutUserUseCase {

    /**
     * Makes the user token worthless at the OIDC Provider.
     *
     * @param userToken the token kept in the user's session
     */
    void logout(UserToken userToken);
}
