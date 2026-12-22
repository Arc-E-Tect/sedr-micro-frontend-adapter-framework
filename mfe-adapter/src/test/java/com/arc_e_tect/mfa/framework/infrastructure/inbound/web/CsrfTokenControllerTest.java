package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DefaultCsrfToken;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CsrfTokenController")
class CsrfTokenControllerTest {

    @Test
    @DisplayName("GET /auth/csrf answers the request's CSRF token, as Spring Security masked it for the request")
    void answersTheRequestsToken() {
        CsrfToken token = new DefaultCsrfToken("X-XSRF-TOKEN", "_csrf", "masked-value");

        assertThat(new CsrfTokenController().csrfToken(token)).isSameAs(token);
    }
}
