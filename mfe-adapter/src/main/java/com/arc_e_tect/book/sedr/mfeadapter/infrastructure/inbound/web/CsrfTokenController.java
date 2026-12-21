package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /auth/csrf} – the CSRF token for a form, such as the logout's: its value as Spring
 * Security masks it for the request, and the names of the header and the form field that carry it.
 *
 * <p>A request with the token in its header may use the cookie's value; a form can't, and needs
 * the masked value from here.
 */
@RestController
public class CsrfTokenController {

    /**
     * @param token the request's CSRF token
     * @return the token, with {@code headerName}, {@code parameterName} and {@code token}
     */
    @GetMapping("/auth/csrf")
    public CsrfToken csrfToken(CsrfToken token) {
        return token;
    }
}
