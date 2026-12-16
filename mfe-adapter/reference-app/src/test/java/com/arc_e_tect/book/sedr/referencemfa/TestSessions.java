package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;

/**
 * Sessions for tests that start behind the login: a real session in the session
 * store, started the way an MFA with a login of its own starts one.
 */
final class TestSessions {

    static final String COOKIE_NAME = "__Host-MFESESSION";

    private TestSessions() {
    }

    /** MockMvc with the session filter in front of the security chain, as in the running application. */
    static MockMvc mockMvc(WebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context)
                .addFilters(sessionFilter(context))
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    /** Starts a session for user {@code jdoe} and returns its cookie. */
    static Cookie startSession(WebApplicationContext context) throws Exception {
        UserToken token = new UserToken("user-token", Instant.now().plusSeconds(600), "jdoe");
        MockHttpServletResponse response = new MockHttpServletResponse();
        sessionFilter(context).doFilter(new MockHttpServletRequest(), response, (req, res) ->
                UserSession.start((HttpServletRequest) req, (HttpServletResponse) res, token));
        return response.getCookie(COOKIE_NAME);
    }

    private static Filter sessionFilter(WebApplicationContext context) {
        return context.getBean("springSessionRepositoryFilter", Filter.class);
    }
}
