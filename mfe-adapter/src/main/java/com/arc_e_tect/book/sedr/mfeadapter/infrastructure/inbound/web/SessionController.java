package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /auth/session} – tells the MFE whether the user has a valid session,
 * which the MFE can't see itself because the session cookie is HttpOnly.
 *
 * <p>The answer is only a status: {@code 200} with an empty body, or {@code 401}
 * with problem details.
 */
@RestController
public class SessionController {

    @GetMapping("/auth/session")
    public ResponseEntity<Void> session(HttpServletRequest request) {
        if (request.getUserPrincipal() == null) {
            throw new AuthenticationException("A valid session is required");
        }
        return ResponseEntity.ok().build();
    }
}
