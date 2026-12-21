package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;

/**
 * The part of the logout that revokes the user's tokens.
 * It runs before Spring Security ends the session, and is never in the way of that: the
 * framework's use case ignores a failing revocation itself, and a failure of an MFA's own use
 * case is logged.
 */
class RevokingLogoutHandler implements LogoutHandler {

    private static final Logger log = LoggerFactory.getLogger(RevokingLogoutHandler.class);

    private final LogoutUserUseCase logoutUserUseCase;

    RevokingLogoutHandler(LogoutUserUseCase logoutUserUseCase) {
        this.logoutUserUseCase = logoutUserUseCase;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        UserSession.userToken(request).ifPresent(userToken -> {
            try {
                logoutUserUseCase.logout(userToken);
            } catch (RuntimeException e) {
                log.warn("Logout of subject '{}' continues without revoking its tokens: {}",
                        userToken.subject(), e.getMessage());
            }
        });
    }
}
