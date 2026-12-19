package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.SessionController;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.config.annotation.web.http.EnableSpringHttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.CookieSerializer.CookieValue;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The session capability's beans: {@code GET /auth/session}, and the attributes of the session cookie
 * and of the CSRF token's cookie, from {@code server.servlet.session.cookie.*} with secure defaults.
 */
@DisplayName("SessionAutoConfiguration")
class SessionAutoConfigurationTest {

    private static final String COOKIE = "server.servlet.session.cookie.";

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SessionAutoConfiguration.class,
                    org.springframework.boot.session.autoconfigure.SessionAutoConfiguration.class))
            .withUserConfiguration(InMemorySessions.class)
            .withPropertyValues("mfe-adapter.security.session.enabled=true");

    @Test
    @DisplayName("GET /auth/session: the framework's controller")
    void sessionController() {
        contextRunner.run(context -> assertThat(context.getBean(SessionController.class)).isNotNull());
    }

    @Nested
    @DisplayName("the cookies, by default")
    class Defaults {

        @Test
        @DisplayName("the session cookie: __Host-MFESESSION, Secure, HttpOnly, SameSite=Lax, path /")
        void sessionCookieAttributes() {
            contextRunner.run(context -> assertThat(sessionCookie(context))
                    .startsWith("__Host-MFESESSION=")
                    .contains("; Path=/", "; Secure", "; HttpOnly", "; SameSite=Lax")
                    .doesNotContain("Domain="));
        }

        @Test
        @DisplayName("the CSRF token's cookie: __Host-XSRF-TOKEN, Secure, SameSite=Lax, path /, readable by the MFE")
        void csrfCookieAttributes() {
            contextRunner.run(context -> {
                Cookie cookie = csrfCookie(context);
                assertThat(cookie.getName()).isEqualTo("__Host-XSRF-TOKEN");
                assertThat(cookie.getPath()).isEqualTo("/");
                assertThat(cookie.getSecure()).isTrue();
                assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
                assertThat(cookie.isHttpOnly()).isFalse();
                assertThat(cookie.getDomain()).isNull();
            });
        }
    }

    @Nested
    @DisplayName("the cookies, as configured")
    class Configured {

        @Test
        @DisplayName("a name of its own: the session cookie's, with the prefix")
        void name() {
            contextRunner.withPropertyValues(COOKIE + "name=SID").run(context -> {
                assertThat(sessionCookie(context)).startsWith("__Host-SID=");
                assertThat(csrfCookie(context).getName()).isEqualTo("__Host-XSRF-TOKEN");
            });
        }

        @Test
        @DisplayName("not Secure: without the prefix, and not Secure")
        void notSecure() {
            contextRunner.withPropertyValues(COOKIE + "secure=false").run(context -> {
                assertThat(sessionCookie(context)).startsWith("MFESESSION=").doesNotContain("Secure").contains("; HttpOnly");
                assertThat(csrfCookie(context).getName()).isEqualTo("XSRF-TOKEN");
                assertThat(csrfCookie(context).getSecure()).isFalse();
            });
        }

        @Test
        @DisplayName("a path other than /: without the prefix, at that path")
        void path() {
            contextRunner.withPropertyValues(COOKIE + "path=/mfa").run(context -> {
                assertThat(sessionCookie(context)).startsWith("MFESESSION=").contains("; Path=/mfa", "; Secure");
                assertThat(csrfCookie(context).getName()).isEqualTo("XSRF-TOKEN");
                assertThat(csrfCookie(context).getPath()).isEqualTo("/mfa");
                assertThat(csrfCookie(context).getSecure()).isTrue();
            });
        }

        @Test
        @DisplayName("a domain: without the prefix, for that domain")
        void domain() {
            contextRunner.withPropertyValues(COOKIE + "domain=example.com").run(context -> {
                assertThat(sessionCookie(context)).startsWith("MFESESSION=").contains("; Domain=example.com");
                assertThat(csrfCookie(context).getName()).isEqualTo("XSRF-TOKEN");
                assertThat(csrfCookie(context).getDomain()).isEqualTo("example.com");
            });
        }

        @Test
        @DisplayName("http-only=false: the session cookie is HttpOnly all the same")
        void httpOnly() {
            contextRunner.withPropertyValues(COOKIE + "http-only=false")
                    .run(context -> assertThat(sessionCookie(context)).contains("; HttpOnly"));
        }

        @Test
        @DisplayName("SameSite=Strict: on both cookies")
        void sameSite() {
            contextRunner.withPropertyValues(COOKIE + "same-site=strict").run(context -> {
                assertThat(sessionCookie(context)).contains("; SameSite=Strict");
                assertThat(csrfCookie(context).getAttribute("SameSite")).isEqualTo("Strict");
            });
        }
    }

    // The Set-Cookie of a session, as Spring Session writes it with the serializer that Spring Boot configures
    private static String sessionCookie(AssertableWebApplicationContext context) {
        CookieSerializer serializer = context.getBean(CookieSerializer.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        serializer.writeCookieValue(new CookieValue(request, response, "session-1"));
        return response.getHeader("Set-Cookie");
    }

    // The CSRF token's cookie as Spring Security adds it; the servlet container writes its SameSite attribute
    private static Cookie csrfCookie(AssertableWebApplicationContext context) {
        CsrfTokenRepository repository = context.getBean(CsrfTokenRepository.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        repository.saveToken(repository.generateToken(request), request, response);
        return response.getCookies()[0];
    }

    // Spring Session with a store, so that Spring Boot configures its cookie serializer
    @Configuration(proxyBeanMethods = false)
    @EnableSpringHttpSession
    static class InMemorySessions {

        @Bean
        MapSessionRepository sessionRepository() {
            return new MapSessionRepository(new java.util.concurrent.ConcurrentHashMap<>());
        }
    }
}
