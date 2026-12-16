package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.MfeAdapterException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.TokenRevocationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Application service for the user's logout.
 * The session that keeps the user token belongs to the web adapter.
 */
public class LogoutApplicationService implements LogoutUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(LogoutApplicationService.class);

    private final TokenRevocationPort tokenRevocation;

    public LogoutApplicationService(TokenRevocationPort tokenRevocation) {
        this.tokenRevocation = tokenRevocation;
    }

    @Override
    public void logout(UserToken userToken) {
        try {
            tokenRevocation.revoke(userToken);
        } catch (MfeAdapterException e) {
            // Nothing keeps a user from logging out; the token stays valid until it expires
            log.warn("The token of subject '{}' could not be revoked", userToken.subject(), e);
        }
        log.info("Subject '{}' logged out", userToken.subject());
    }
}
