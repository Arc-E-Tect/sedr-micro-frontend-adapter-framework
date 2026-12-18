package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The protection against cross-site request forgery, in front of a mocked request
 * pipeline: another site can make the browser send the session cookie, but it can't
 * read the CSRF token, so it can't repeat that in a header.
 * {@link SessionTest} covers the logout and the token's renewal at login.
 */
// Every method on one path: the protection is about methods, whatever the microservice offers
@SpringBootTest(properties = {
        "mfe-adapter.exposed-operations.operations[0].methods=GET,HEAD,OPTIONS,POST,PUT,PATCH,DELETE",
        "mfe-adapter.exposed-operations.operations[0].path=/v1/familyties/lastnames/{lastName}"
})
@ActiveProfiles("test")
@DisplayName("The CSRF protection")
class CsrfProtectionTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private HandleRequestUseCase handleRequestUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = TestSessions.mockMvc(context);
        given(handleRequestUseCase.handle(any(), any()))
                .willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Nested
    @DisplayName("of a request with a valid session")
    class WithSession {

        private Cookie session;

        @BeforeEach
        void startSession() throws Exception {
            session = TestSessions.startSession(context);
        }

        @ParameterizedTest
        @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
        @DisplayName("refuses a write without a token")
        void writeWithoutToken_isRefused(String method) throws Exception {
            expectRefused(mockMvc.perform(request(HttpMethod.valueOf(method), PATH).cookie(session)));
        }

        @ParameterizedTest
        @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
        @DisplayName("lets a write with the token in cookie and header through")
        void writeWithToken_isProxied(String method) throws Exception {
            mockMvc.perform(request(HttpMethod.valueOf(method), PATH).cookie(session).with(TestSessions.csrfToken()))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).should().handle(any(), any());
        }

        @Test
        @DisplayName("refuses a write with the token in the cookie only, which is all another site can cause")
        void tokenInCookieOnly_isRefused() throws Exception {
            expectRefused(mockMvc.perform(post(PATH)
                    .cookie(session, new Cookie(TestSessions.CSRF_COOKIE_NAME, "a-csrf-token"))));
        }

        @Test
        @DisplayName("refuses a write with a token in the header only")
        void tokenInHeaderOnly_isRefused() throws Exception {
            expectRefused(mockMvc.perform(post(PATH).cookie(session)
                    .header(TestSessions.CSRF_HEADER, "a-csrf-token")));
        }

        @Test
        @DisplayName("refuses a write with another token in the header than in the cookie")
        void differentTokens_areRefused() throws Exception {
            expectRefused(mockMvc.perform(post(PATH)
                    .cookie(session, new Cookie(TestSessions.CSRF_COOKIE_NAME, "a-csrf-token"))
                    .header(TestSessions.CSRF_HEADER, "another-csrf-token")));
        }

        @Test
        @DisplayName("refuses a write with a token under the name without prefix, which a sibling subdomain can plant")
        void tokenUnderNameWithoutPrefix_isRefused() throws Exception {
            expectRefused(mockMvc.perform(post(PATH).cookie(session)
                    .with(TestSessions.csrfToken(new Cookie("XSRF-TOKEN", "a-planted-token")))));
        }

        @ParameterizedTest
        @ValueSource(strings = {"GET", "HEAD", "OPTIONS"})
        @DisplayName("asks no token for a safe method")
        void safeMethod_needsNoToken(String method) throws Exception {
            mockMvc.perform(request(HttpMethod.valueOf(method), PATH).cookie(session))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("gives the MFE a token")
    class TheToken {

        @Test
        @DisplayName("with the answer to its first request, also without a session, and a write with it is let through")
        void firstAnswerHasToken() throws Exception {
            MockHttpServletResponse response = mockMvc.perform(get("/auth/session"))
                    .andExpect(status().isUnauthorized())
                    .andReturn().getResponse();
            Cookie token = TestSessions.cookie(response, TestSessions.CSRF_COOKIE_NAME);

            assertThat(token).isNotNull();
            mockMvc.perform(post(PATH).cookie(TestSessions.startSession(context)).with(TestSessions.csrfToken(token)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("once: a browser that has one keeps it")
        void existingTokenIsKept() throws Exception {
            mockMvc.perform(get(PATH)
                            .cookie(TestSessions.startSession(context),
                                    new Cookie(TestSessions.CSRF_COOKIE_NAME, "a-csrf-token")))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }

        @Test
        @DisplayName("in a cookie that JavaScript can read, and that is Secure, SameSite=Lax and for this host only")
        void cookieAttributes() throws Exception {
            assertThat(attributesOf(TestSessions.CSRF_COOKIE_NAME))
                    .containsExactlyInAnyOrder("Path=/", "Secure", "SameSite=Lax");
        }

        @Nested
        @TestPropertySource(properties = {
                "server.servlet.session.cookie.name=mfa-session",
                "server.servlet.session.cookie.same-site=strict"})
        @DisplayName("with another name and SameSite=Strict for the session cookie")
        class SameSiteStrict {

            @Test
            @DisplayName("in a cookie with its own name and the same SameSite")
            void followsSameSite() throws Exception {
                assertThat(attributesOf(TestSessions.CSRF_COOKIE_NAME))
                        .containsExactlyInAnyOrder("Path=/", "Secure", "SameSite=Strict");
            }
        }

        @Nested
        @TestPropertySource(properties = "server.servlet.session.cookie.secure=false")
        @DisplayName("with Secure switched off for the session cookie, as in the local profile")
        class NotSecure {

            @Test
            @DisplayName("in a cookie without the __Host- prefix, which browsers refuse without Secure")
            void hasNoPrefix() throws Exception {
                assertThat(attributesOf("XSRF-TOKEN")).containsExactlyInAnyOrder("Path=/", "SameSite=Lax");
            }
        }

        @Nested
        @TestPropertySource(properties = {
                "server.servlet.session.cookie.domain=example.com",
                "server.servlet.session.cookie.path=/mfa"})
        @DisplayName("with a domain and a path for the session cookie")
        class WithDomainAndPath {

            @Test
            @DisplayName("in a cookie with the same domain and path, so without the __Host- prefix")
            void hasNoPrefix() throws Exception {
                assertThat(attributesOf("XSRF-TOKEN"))
                        .containsExactlyInAnyOrder("Path=/mfa", "Domain=example.com", "Secure", "SameSite=Lax");
            }
        }

        // Not from the Set-Cookie header: MockMvc leaves SameSite out of it
        private Stream<String> attributesOf(String cookieName) throws Exception {
            MockHttpServletResponse response = mockMvc.perform(get("/auth/session")).andReturn().getResponse();
            Cookie cookie = TestSessions.cookie(response, cookieName);
            assertThat(cookie).as("cookie " + cookieName).isNotNull();
            return cookie.getAttributes().entrySet().stream()
                    .map(attribute -> attribute.getValue().isEmpty()
                            ? attribute.getKey()
                            : attribute.getKey() + "=" + attribute.getValue())
                    // No expiry date: the server doesn't send it, and the browser drops the cookie when it closes
                    .filter(attribute -> !attribute.equals("Max-Age=-1"));
        }
    }

    @Nested
    @DisplayName("with a CsrfTokenRepository bean of the application")
    class OwnRepository {

        @TestConfiguration
        static class Configuration {

            @Bean
            CsrfTokenRepository csrfTokenRepository() {
                CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
                repository.setCookieName("own-token");
                repository.setHeaderName("X-Own-Token");
                return repository;
            }
        }

        @Test
        @DisplayName("uses that one instead of the framework's")
        void isUsed() throws Exception {
            Cookie session = TestSessions.startSession(context);

            expectRefused(mockMvc.perform(post(PATH).cookie(session).with(TestSessions.csrfToken())));
            mockMvc.perform(post(PATH).cookie(session, new Cookie("own-token", "a-csrf-token"))
                            .header("X-Own-Token", "a-csrf-token"))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.login.enabled=false",
            "mfe-adapter.security.session.enabled=false",
            "mfe-adapter.security.token-exchange.enabled=false",
            "mfe-adapter.security.token-relay.enabled=false"})
    @DisplayName("with sessions off")
    class SessionsOff {

        @Test
        @DisplayName("is off too: there is no cookie to abuse, so a write needs no token and the MFE gets none")
        void writeNeedsNoToken() throws Exception {
            mockMvc.perform(post(PATH))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

            then(handleRequestUseCase).should().handle(any(), any());
        }
    }

    private void expectRefused(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("A valid CSRF token is required"))
                .andExpect(jsonPath("$.instance").value(PATH));

        then(handleRequestUseCase).shouldHaveNoInteractions();
    }
}
