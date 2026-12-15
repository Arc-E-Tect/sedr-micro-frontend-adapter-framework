package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.ValidationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.ConnectException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test of the framework's error handling: how the framework's
 * controllers answer, as RFC 9457 problem details ({@code application/problem+json}),
 * when handling a request fails.
 */
@DisplayName("MfeAdapterExceptionHandler")
class MfeAdapterExceptionHandlerTest {

    private static final String MICROSERVICE_PROBLEM = """
            {"title":"Not Found","status":404,
             "detail":"No person with last name Ghost","instance":"/v1/familyties/lastnames/Ghost"}""";

    private HandleRequestUseCase handleRequestUseCase;
    private AuthenticateUserUseCase authenticateUserUseCase;
    private MfeAdapterProperties props;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        handleRequestUseCase = mock(HandleRequestUseCase.class);
        authenticateUserUseCase = mock(AuthenticateUserUseCase.class);
        props = new MfeAdapterProperties();
        props.getSession().setRequired(false);
        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new MfeAdapterProxyController(handleRequestUseCase, props, Optional.empty()),
                        new AuthenticationController(authenticateUserUseCase, mock(IdentityProviderPort.class), props),
                        new ConsumerController())
                .setControllerAdvice(new MfeAdapterExceptionHandler())
                .build();
    }

    // -----------------------------------------------------------------
    // The microservice's own answers are forwarded, not handled
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an error answer of the microservice reaches the MFE with its status, body and headers")
    void microserviceErrorAnswer_isForwarded() throws Exception {
        given(handleRequestUseCase.handle(any())).willReturn(ProxiedResponse.builder()
                .statusCode(404)
                .headers(Map.of("Content-Type", List.of("application/problem+json"), "X-Custom-Header", List.of("keep-me")))
                .body(MICROSERVICE_PROBLEM.getBytes())
                .build());

        mockMvc.perform(get("/v1/familyties/lastnames/Ghost"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Custom-Header", "keep-me"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(MICROSERVICE_PROBLEM, JsonCompareMode.STRICT));
    }

    // -----------------------------------------------------------------
    // The MFA's own answers
    // -----------------------------------------------------------------

    @Test
    @DisplayName("no session cookie while sessions are required → 401 problem details")
    void noSessionCookie_is401Problem() throws Exception {
        props.getSession().setRequired(true);

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                401, "Unauthorized", "No session cookie", "/v1/familyties");
    }

    @Test
    @DisplayName("AuthenticationException → 401 problem details")
    void authenticationException_is401() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new AuthenticationException("Session expired"));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                401, "Unauthorized", "Session expired", "/v1/familyties");
    }

    @Test
    @DisplayName("ValidationException → 422 problem details with an error per validation error, without a pointer")
    void validationException_is422() throws Exception {
        given(handleRequestUseCase.handle(any()))
                .willThrow(new ValidationException(List.of("firstName is required", "lastName is required")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                422, "Unprocessable Content", "The request is not valid", "/v1/familyties")
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].detail").value("firstName is required"))
                .andExpect(jsonPath("$.errors[1].detail").value("lastName is required"))
                .andExpect(jsonPath("$.errors[0].pointer").doesNotExist());
    }

    // -----------------------------------------------------------------
    // The services behind the MFA fail
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an upstream service cannot be reached → 503 problem details")
    void upstreamUnavailable_is503() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new UpstreamUnavailableException(
                "microservice", new ConnectException("Connection refused: localhost/127.0.0.1:8081")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                503, "Service Unavailable", "The microservice is unavailable", "/v1/familyties")
                .andExpect(content().string(not(containsString("Connection refused"))));
    }

    @Test
    @DisplayName("an upstream service answers with an error or an unusable body → 502 problem details")
    void badUpstreamResponse_is502() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new BadUpstreamResponseException(
                "authorization service", new IllegalStateException("500 Internal Server Error from POST /token/swap")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                502, "Bad Gateway", "The authorization service returned an unusable response", "/v1/familyties")
                .andExpect(content().string(not(containsString("token/swap"))));
    }

    // -----------------------------------------------------------------
    // The MFA itself fails
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an unexpected exception inside the MFA → 500 problem details without internal details")
    void unexpectedException_is500WithoutDetails() throws Exception {
        given(handleRequestUseCase.handle(any()))
                .willThrow(new NullPointerException("secret internal detail"));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                500, "Internal Server Error", "An unexpected error occurred", "/v1/familyties")
                .andExpect(content().string(not(containsString("secret internal detail"))))
                .andExpect(content().string(not(containsString("NullPointerException"))));
    }

    // -----------------------------------------------------------------
    // The authentication endpoints
    // -----------------------------------------------------------------

    @Test
    @DisplayName("/auth/callback without a code → 400 problem details")
    void authCallbackWithoutCode_is400Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/auth/callback")),
                400, "Bad Request", "Required parameter 'code' is not present.", "/auth/callback");
    }

    @Test
    @DisplayName("/auth/callback when the OIDC provider cannot be reached → 503 problem details")
    void authCallbackOidcProviderUnavailable_is503() throws Exception {
        given(authenticateUserUseCase.authenticate(anyString(), anyString()))
                .willThrow(new UpstreamUnavailableException("OIDC provider", new ConnectException()));

        expectProblem(mockMvc.perform(get("/auth/callback").param("code", "abc")),
                503, "Service Unavailable", "The OIDC provider is unavailable", "/auth/callback");
    }

    @Test
    @DisplayName("problem details carry no members of the former error format")
    void problem_hasNoFormerMembers() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new AuthenticationException("Session expired"));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.messages").doesNotExist())
                .andExpect(jsonPath("$.path").doesNotExist())
                .andExpect(jsonPath("$.timestamp").doesNotExist());
    }

    // -----------------------------------------------------------------
    // The consuming application's own controllers are left alone
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an exception in a controller of the consuming application is not handled by the framework")
    void consumerControllerException_isNotHandled() {
        assertThatThrownBy(() -> mockMvc.perform(get("/consumer/fail")))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("the consumer's own failure");
    }

    private static ResultActions expectProblem(ResultActions result, int status, String title, String detail,
                                               String instance) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").doesNotExist())
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").value(detail))
                .andExpect(jsonPath("$.instance").value(instance));
    }

    @RestController
    static class ConsumerController {

        @GetMapping("/consumer/fail")
        String fail() {
            throw new IllegalStateException("the consumer's own failure");
        }
    }
}
