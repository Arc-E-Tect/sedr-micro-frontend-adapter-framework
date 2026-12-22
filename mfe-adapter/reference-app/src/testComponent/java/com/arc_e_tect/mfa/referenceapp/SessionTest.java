package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.github.tomakehurst.wiremock.http.Fault;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The user's session in the running application, from login to logout, with
 * Spring Session and its default store: the identity provider is a stub
 * ({@link StubIdentityProvider}), and only the request pipeline is mocked.
 */
@SpringBootTest(properties = "logging.level.com.arc_e_tect.book.sedr.mfeadapter=TRACE")
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("The user's session")
class SessionTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";
    private static final StubIdentityProvider identityProvider = new StubIdentityProvider();

    @DynamicPropertySource
    static void identityProvider(DynamicPropertyRegistry registry) {
        identityProvider.register(registry);
    }

    @AfterAll
    static void stopIdentityProvider() {
        identityProvider.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private HandleRequestUseCase handleRequestUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM SPRING_SESSION");
        mockMvc = TestSessions.mockMvc(context);
        identityProvider.reset();
        given(handleRequestUseCase.handle(any(), any()))
                .willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Nested
    @DisplayName("has a cookie that")
    class TheCookie {

        @Test
        @DisplayName("is HttpOnly, Secure, SameSite=Lax, for the whole host only, and ends with the browser")
        void hasSecureAttributes() throws Exception {
            String setCookie = login("__Host-MFESESSION").header();

            assertThat(setCookie).startsWith("__Host-MFESESSION=");
            assertThat(attributes(setCookie)).containsExactlyInAnyOrder("Path=/", "Secure", "HttpOnly", "SameSite=Lax");
        }

        @Nested
        @TestPropertySource(properties = {
                "server.servlet.session.cookie.name=mfa-session",
                "server.servlet.session.cookie.same-site=strict",
                "server.servlet.session.cookie.http-only=false"})
        @DisplayName("with its own name, SameSite=Strict and HttpOnly switched off")
        class Configured {

            @Test
            @DisplayName("follows the configuration, but stays HttpOnly")
            void followsConfigurationButStaysHttpOnly() throws Exception {
                String setCookie = login("__Host-mfa-session").header();

                assertThat(attributes(setCookie))
                        .containsExactlyInAnyOrder("Path=/", "Secure", "HttpOnly", "SameSite=Strict");
            }
        }

        @Nested
        @TestPropertySource(properties = "server.servlet.session.cookie.secure=false")
        @DisplayName("with Secure switched off, as in the local profile")
        class NotSecure {

            @Test
            @DisplayName("has no __Host- prefix, which browsers refuse without Secure")
            void hasNoPrefix() throws Exception {
                String setCookie = login("MFESESSION").header();

                assertThat(setCookie).startsWith("MFESESSION=");
                assertThat(attributes(setCookie)).containsExactlyInAnyOrder("Path=/", "HttpOnly", "SameSite=Lax");
            }
        }

        @Nested
        @TestPropertySource(properties = "server.servlet.session.cookie.domain=example.com")
        @DisplayName("with a domain")
        class WithDomain {

            @Test
            @DisplayName("has no __Host- prefix, which browsers refuse with a domain")
            void hasNoPrefix() throws Exception {
                assertThat(login("MFESESSION").header())
                        .startsWith("MFESESSION=").contains("Domain=example.com").contains("Secure");
            }
        }

        @Nested
        @TestPropertySource(properties = "server.servlet.session.cookie.path=/mfa")
        @DisplayName("with a path of its own")
        class WithPath {

            @Test
            @DisplayName("has no __Host- prefix, which browsers refuse with another path than /")
            void hasNoPrefix() throws Exception {
                assertThat(login("MFESESSION").header())
                        .startsWith("MFESESSION=").contains("Path=/mfa").contains("Secure");
            }
        }
    }

    @Nested
    @DisplayName("is checked with GET /auth/session, which")
    class SessionEndpoint {

        @Test
        @DisplayName("answers 200 without any data about the user")
        void withSession() throws Exception {
            mockMvc.perform(get("/auth/session").cookie(login().cookie()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(""));
        }

        @Test
        @DisplayName("answers 401 problem details without a session, and starts none")
        void withoutSession() throws Exception {
            mockMvc.perform(get("/auth/session"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("A valid session is required"))
                    .andExpect(cookie().doesNotExist(TestSessions.COOKIE_NAME));

            assertThat(storedSessions()).isZero();
        }
    }

    @Nested
    @DisplayName("gives the request pipeline")
    class Pipeline {

        @Test
        @DisplayName("the user's token next to the request, and no cookie in the request")
        void tokenNextToRequest() throws Exception {
            mockMvc.perform(get(PATH).cookie(login().cookie()).header("Cookie", "a=b").header("Accept", "text/plain"))
                    .andExpect(status().isOk());

            ArgumentCaptor<ProxiedRequest> request = ArgumentCaptor.captor();
            ArgumentCaptor<UserToken> userToken = ArgumentCaptor.captor();
            then(handleRequestUseCase).should().handle(request.capture(), userToken.capture());
            assertThat(userToken.getValue().tokenValue()).isEqualTo(StubIdentityProvider.ACCESS_TOKEN);
            assertThat(request.getValue().getHeaders().keySet())
                    .contains("Accept")
                    .noneMatch("cookie"::equalsIgnoreCase);
        }
    }

    @Nested
    @DisplayName("starts anew at login:")
    class Start {

        @Test
        @DisplayName("a session that existed before the login is gone afterwards")
        void existingSessionIsReplaced() throws Exception {
            Cookie before = login().cookie();

            Cookie after = login(TestSessions.COOKIE_NAME, before).cookie();

            assertThat(after.getValue()).isNotEqualTo(before.getValue());
            mockMvc.perform(get(PATH).cookie(before)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(PATH).cookie(after)).andExpect(status().isOk());
        }

        @Test
        @DisplayName("a CSRF token that was known before the login is replaced by a new one")
        void csrfTokenIsReplaced() throws Exception {
            Cookie before = new Cookie(TestSessions.CSRF_COOKIE_NAME, "known-before-the-login");

            Cookie after = TestSessions.cookie(identityProvider.login(mockMvc, null, before),
                    TestSessions.CSRF_COOKIE_NAME);

            assertThat(after).isNotNull();
            assertThat(after.getValue()).isNotBlank().isNotEqualTo(before.getValue());
        }
    }

    @Nested
    @DisplayName("ends")
    class End {

        @Test
        @DisplayName("at logout: the token is revoked, the session deleted and the cookie expired")
        void atLogout() throws Exception {
            Cookie cookie = login().cookie();

            mockMvc.perform(post("/auth/logout").cookie(cookie).with(TestSessions.csrfToken()))
                    .andExpect(status().isNoContent())
                    // Spring Security's logout expires the CSRF token's cookie too: the next request gets a new token
                    .andExpect(header().stringValues(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.hasItems(
                            org.hamcrest.Matchers.allOf(
                                    org.hamcrest.Matchers.startsWith("__Host-MFESESSION=;"),
                                    org.hamcrest.Matchers.containsString("Max-Age=0"),
                                    org.hamcrest.Matchers.containsString("Secure")),
                            org.hamcrest.Matchers.allOf(
                                    org.hamcrest.Matchers.startsWith("__Host-XSRF-TOKEN=;"),
                                    org.hamcrest.Matchers.containsString("Max-Age=0")))));

            assertThat(identityProvider.revocationRequests()).hasSize(1);
            assertThat(StubIdentityProvider.form(identityProvider.revocationRequests().getFirst()))
                    .containsEntry("token", StubIdentityProvider.ACCESS_TOKEN);
            assertThat(storedSessions()).isZero();
            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("at logout: the refresh token is revoked too")
        void atLogout_refreshTokenIsRevoked() throws Exception {
            identityProvider.loginGrants(600L, "a-refresh-token");
            Cookie cookie = login().cookie();

            mockMvc.perform(post("/auth/logout").cookie(cookie).with(TestSessions.csrfToken()))
                    .andExpect(status().isNoContent());

            assertThat(identityProvider.revocationRequests().stream().map(StubIdentityProvider::form))
                    .extracting(form -> form.get("token_type_hint"), form -> form.get("token"))
                    .containsExactly(
                            tuple("refresh_token", "a-refresh-token"),
                            tuple("access_token", StubIdentityProvider.ACCESS_TOKEN));
        }

        @Test
        @DisplayName("at logout, also when the identity provider can't revoke the token")
        void atLogout_whenRevocationFails() throws Exception {
            Cookie cookie = login().cookie();
            identityProvider.revocationAnswers(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));

            mockMvc.perform(post("/auth/logout").cookie(cookie).with(TestSessions.csrfToken()))
                    .andExpect(status().isNoContent())
                    .andExpect(cookie().maxAge(TestSessions.COOKIE_NAME, 0));

            assertThat(storedSessions()).isZero();
            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("not at a logout without a CSRF token: another site can't log the user out")
        void notAtLogoutWithoutCsrfToken() throws Exception {
            Cookie cookie = login().cookie();

            mockMvc.perform(post("/auth/logout").cookie(cookie))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("A valid CSRF token is required"));

            assertThat(identityProvider.revocationRequests()).isEmpty();
            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isOk());
        }

        @Test
        @DisplayName("logout without a session does nothing")
        void logoutWithoutSession() throws Exception {
            mockMvc.perform(post("/auth/logout").with(TestSessions.csrfToken())).andExpect(status().isNoContent());

            assertThat(identityProvider.revocationRequests()).isEmpty();
            assertThat(storedSessions()).isZero();
        }

        @Test
        @DisplayName("after 30 minutes without a request")
        void whenIdle() throws Exception {
            Cookie cookie = login().cookie();
            age("LAST_ACCESS_TIME", Duration.ofMinutes(31));

            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("8 hours after the login, however active the user is")
        void atMaximumLifetime() throws Exception {
            Cookie cookie = login().cookie();
            age("CREATION_TIME", Duration.ofHours(8).plusSeconds(1));

            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isUnauthorized());

            assertThat(storedSessions()).isZero();
        }

        @Test
        @DisplayName("not before the maximum lifetime")
        void notBeforeMaximumLifetime() throws Exception {
            Cookie cookie = login().cookie();
            age("CREATION_TIME", Duration.ofHours(7));

            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isOk());
        }

        @Nested
        @TestPropertySource(properties = "mfe-adapter.session.max-lifetime=1h")
        @DisplayName("with mfe-adapter.session.max-lifetime=1h")
        class ConfiguredMaximum {

            @Test
            @DisplayName("an hour after the login")
            void atConfiguredMaximum() throws Exception {
                Cookie cookie = login().cookie();
                age("CREATION_TIME", Duration.ofMinutes(61));

                mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isUnauthorized());
            }
        }

        private void age(String column, Duration age) {
            jdbc.update("UPDATE SPRING_SESSION SET " + column + " = ?", Instant.now().minus(age).toEpochMilli());
        }
    }

    @Nested
    @DisplayName("has an id that is a credential:")
    class Confidential {

        @Test
        @DisplayName("no log line and no response body contains it, from login to a rejected request after logout")
        void idIsNeitherLoggedNorReturned(CapturedOutput output) throws Exception {
            Cookie cookie = login().cookie();
            String id = jdbc.queryForObject("SELECT SESSION_ID FROM SPRING_SESSION", String.class);
            assertThat(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)).isEqualTo(id);

            mockMvc.perform(get(PATH).cookie(cookie)).andExpect(status().isOk());
            mockMvc.perform(post("/auth/logout").cookie(cookie).with(TestSessions.csrfToken()))
                    .andExpect(status().isNoContent());
            String body = mockMvc.perform(get(PATH).cookie(cookie))
                    .andExpect(status().isUnauthorized())
                    .andReturn().getResponse().getContentAsString();

            assertThat(body).doesNotContain(id).doesNotContain(cookie.getValue());
            // The framework logs at TRACE here, so the output holds everything it can log
            assertThat(output.getAll()).contains("jdoe").doesNotContain(id).doesNotContain(cookie.getValue());
        }
    }

    private record Login(String header, Cookie cookie) {
    }

    private Login login() throws Exception {
        return login(TestSessions.COOKIE_NAME);
    }

    private Login login(String cookieName, Cookie... cookies) throws Exception {
        var response = identityProvider.login(mockMvc, null, cookies);
        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getCookie(cookieName)).isNotNull();
        return new Login(TestSessions.setCookie(response, cookieName), response.getCookie(cookieName));
    }

    private static String[] attributes(String setCookie) {
        return setCookie.substring(setCookie.indexOf(';') + 1).trim().split("; ");
    }

    private Integer storedSessions() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
    }
}
