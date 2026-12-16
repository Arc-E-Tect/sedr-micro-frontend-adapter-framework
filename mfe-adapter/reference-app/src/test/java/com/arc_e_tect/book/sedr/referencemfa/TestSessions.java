package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.stream.Stream;

/**
 * Sessions for tests that start behind the login: a real session in the session
 * store, started the way an MFA with a login of its own starts one.
 * Also the CSRF token that a browser with a session needs for a write.
 */
final class TestSessions {

    static final String COOKIE_NAME = "__Host-MFESESSION";
    static final String CSRF_COOKIE_NAME = "__Host-XSRF-TOKEN";
    static final String CSRF_HEADER = "X-XSRF-TOKEN";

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
        return startSession(context, new UserToken("user-token", Instant.now().plusSeconds(600), "jdoe"));
    }

    /** Starts a session with this user token and returns its cookie. */
    static Cookie startSession(WebApplicationContext context, UserToken token) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        sessionFilter(context).doFilter(new MockHttpServletRequest(), response, (req, res) ->
                UserSession.start((HttpServletRequest) req, (HttpServletResponse) res, token));
        return response.getCookie(COOKIE_NAME);
    }

    /** Sends a CSRF token the way an MFE does: the value of the cookie, repeated in the header. */
    static RequestPostProcessor csrfToken() {
        return csrfToken(new Cookie(CSRF_COOKIE_NAME, "a-csrf-token"));
    }

    /** Sends the CSRF token in this cookie the way an MFE does, next to the request's other cookies. */
    static RequestPostProcessor csrfToken(Cookie token) {
        return request -> {
            Cookie[] others = request.getCookies() == null ? new Cookie[0] : request.getCookies();
            request.setCookies(Stream.concat(Stream.of(others), Stream.of(token)).toArray(Cookie[]::new));
            request.addHeader(CSRF_HEADER, token.getValue());
            return request;
        };
    }

    /** The cookie with this name as the browser keeps it: the last one that the response sets. */
    static Cookie cookie(MockHttpServletResponse response, String name) {
        return Stream.of(response.getCookies())
                .filter(cookie -> cookie.getName().equals(name))
                .reduce((first, last) -> last)
                .orElse(null);
    }

    /** The {@code Set-Cookie} header for the cookie with this name. */
    static String setCookie(MockHttpServletResponse response, String name) {
        return response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith(name + "="))
                .reduce((first, last) -> last)
                .orElse(null);
    }

    private static Filter sessionFilter(WebApplicationContext context) {
        return context.getBean("springSessionRepositoryFilter", Filter.class);
    }
}
