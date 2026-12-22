package com.arc_e_tect.mfa.framework.domain.port.outbound;

import com.arc_e_tect.mfa.framework.domain.model.UserToken;

/**
 * Secondary port – the revocation of a user token by the OIDC Provider that issued it.
 */
public interface TokenRevocationPort {

    /**
     * Revokes the token, and its refresh token if there is one, when the provider
     * supports that.
     *
     * @param userToken the token to revoke
     */
    void revoke(UserToken userToken);
}
