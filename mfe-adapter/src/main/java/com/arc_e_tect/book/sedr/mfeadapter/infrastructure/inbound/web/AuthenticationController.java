package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /auth/logout} – ends the session and revokes the user token at the
 * OIDC Provider.
 *
 * <p>The login itself, {@code GET /auth/login} and {@code /auth/callback}, is part of the
 * security filter chain: {@link com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.OidcLogin}.
 */
@RestController
public class AuthenticationController {

    private final LogoutUserUseCase logoutUserUseCase;

    public AuthenticationController(LogoutUserUseCase logoutUserUseCase) {
        this.logoutUserUseCase = logoutUserUseCase;
    }

    /**
     * Logs the user out: revokes the user token and ends the session, which expires
     * its cookie.
     * The session ends whatever happens to the token.
     */
    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        try {
            UserSession.userToken(request).ifPresent(logoutUserUseCase::logout);
        } finally {
            UserSession.end(request);
        }
        return ResponseEntity.noContent().build();
    }
}
