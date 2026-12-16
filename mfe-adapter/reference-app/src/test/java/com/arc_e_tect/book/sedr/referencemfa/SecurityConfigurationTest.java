package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security slice test: the framework's security chain, with its filters and
 * controllers, as the reference application gets it from the auto-configuration,
 * in front of mocked use cases and outbound ports. The sessions are real;
 * {@link SessionTest} covers their life from login to logout.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("SecurityConfiguration")
class SecurityConfigurationTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private HandleRequestUseCase handleRequestUseCase;

    @MockitoBean
    private IdentityProviderPort identityProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = TestSessions.mockMvc(context);
        given(handleRequestUseCase.handle(any(), any()))
                .willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Test
    @DisplayName("lets a request with a valid session reach the proxy")
    void proxiesRequestWithValidSession() throws Exception {
        mockMvc.perform(get("/v1/familyties/lastnames/Smith")
                        .cookie(TestSessions.startSession(context)))
                .andExpect(status().isOk());

        then(handleRequestUseCase).should().handle(any(), any());
    }

    @Test
    @DisplayName("answers 401 to a request without a session")
    void rejectsRequestWithoutSession() throws Exception {
        mockMvc.perform(get("/v1/familyties/lastnames/Smith"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").doesNotExist())
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("A valid session is required"))
                .andExpect(jsonPath("$.instance").value("/v1/familyties/lastnames/Smith"));

        then(handleRequestUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("answers 401 to a request with an unknown session")
    void rejectsRequestWithUnknownSession() throws Exception {
        mockMvc.perform(get("/v1/familyties/lastnames/Smith")
                        .cookie(new Cookie(TestSessions.COOKIE_NAME, "unknown-session")))
                .andExpect(status().isUnauthorized());

        then(handleRequestUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("lets a request without a session reach /auth/login")
    void loginIsReachableWithoutSession() throws Exception {
        given(identityProvider.buildAuthorizationUrl(anyString(), anyString()))
                .willReturn("http://localhost:8090/authorize");

        mockMvc.perform(get("/auth/login"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("http://localhost:8090/authorize"));
    }

    @Test
    @DisplayName("lets a request without a session reach the health endpoint")
    void healthIsReachableWithoutSession() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("lets an error dispatch without a session through, so an error isn't reported as 401")
    void errorDispatchIsNotRejected() throws Exception {
        mockMvc.perform(get("/error").with(request -> {
                    request.setDispatcherType(DispatcherType.ERROR);
                    request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 500);
                    request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/auth/login");
                    return request;
                }))
                .andExpect(status().isInternalServerError());
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.login.enabled=false",
            "mfe-adapter.security.token-exchange.enabled=false",
            "mfe-adapter.security.token-relay.enabled=false"})
    @DisplayName("when sessions are on and login is off")
    class SessionsWithoutLogin {

        @Test
        @DisplayName("lets a request with a valid session reach the proxy")
        void proxiesRequestWithValidSession() throws Exception {
            mockMvc.perform(get("/v1/familyties/lastnames/Smith")
                            .cookie(TestSessions.startSession(context)))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).should().handle(any(), any());
        }

        @Test
        @DisplayName("answers 401 to /auth/login without a session: without login it is an ordinary proxied path")
        void authPathRequiresSession() throws Exception {
            mockMvc.perform(get("/auth/login"))
                    .andExpect(status().isUnauthorized());

            then(handleRequestUseCase).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("answers GET /auth/session itself: the session capability provides it")
        void sessionEndpointIsAvailable() throws Exception {
            mockMvc.perform(get("/auth/session"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(get("/auth/session").cookie(TestSessions.startSession(context)))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).shouldHaveNoInteractions();
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.login.enabled=false",
            "mfe-adapter.security.session.enabled=false",
            "mfe-adapter.security.token-exchange.enabled=false",
            "mfe-adapter.security.token-relay.enabled=false"})
    @DisplayName("when sessions are off")
    class SessionsOff {

        @Test
        @DisplayName("lets a request without a session reach the proxy")
        void proxiesRequestWithoutSession() throws Exception {
            mockMvc.perform(get("/v1/familyties/lastnames/Smith"))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Set-Cookie"));

            then(handleRequestUseCase).should().handle(any(), isNull());
        }
    }
}
