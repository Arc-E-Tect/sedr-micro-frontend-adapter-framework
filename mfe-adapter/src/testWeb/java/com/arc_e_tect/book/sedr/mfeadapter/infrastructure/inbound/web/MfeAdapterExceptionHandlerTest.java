package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.MalformedRequestException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.ValidationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.headers.HeaderPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    private LogoutUserUseCase logoutUserUseCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        handleRequestUseCase = mock(HandleRequestUseCase.class);
        logoutUserUseCase = mock(LogoutUserUseCase.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new MfeAdapterProxyController(new MfeAdapterProxy(handleRequestUseCase, Optional.empty(), new HeaderPolicy(new MfeAdapterProperties())), everything()),
                        new AuthenticationController(logoutUserUseCase),
                        new SessionController(),
                        new ConsumerController(),
                        new ForwardingConsumerController(new MfeAdapterProxy(handleRequestUseCase, Optional.empty(), new HeaderPolicy(new MfeAdapterProperties()))))
                .setControllerAdvice(new MfeAdapterExceptionHandler())
                .build();
    }

    // -----------------------------------------------------------------
    // The microservice's own answers are forwarded, not handled
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an error answer of the microservice reaches the MFE with its status, body and headers")
    void microserviceErrorAnswer_isForwarded() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willReturn(ProxiedResponse.builder()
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
    @DisplayName("an operation that the MFA doesn't expose → 404 problem details, and nothing is forwarded")
    void operationNotExposed_is404Problem() throws Exception {
        MockMvc closed = MockMvcBuilders
                .standaloneSetup(new MfeAdapterProxyController(new MfeAdapterProxy(handleRequestUseCase, Optional.empty(), new HeaderPolicy(new MfeAdapterProperties())),
                        ExposedOperations.of(new MfeAdapterProperties.ExposedOperations(), false)))
                .setControllerAdvice(new MfeAdapterExceptionHandler())
                .build();

        expectProblem(closed.perform(get("/v1/secrets")),
                404, "Not Found", "The MFA does not offer this operation", "/v1/secrets");
        verifyNoInteractions(handleRequestUseCase);
    }

    @Test
    @DisplayName("/auth/session without a user → 401 problem details, also in a security chain of the MFA's own")
    void sessionEndpointWithoutUser_is401Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/auth/session")),
                401, "Unauthorized", "A valid session is required", "/auth/session");
    }

    @Test
    @DisplayName("AuthenticationException → 401 problem details")
    void authenticationException_is401() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new AuthenticationException("Session expired"));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                401, "Unauthorized", "Session expired", "/v1/familyties");
    }

    @Test
    @DisplayName("ValidationException → 422 problem details with an error per validation error, without a pointer")
    void validationException_is422() throws Exception {
        given(handleRequestUseCase.handle(any(), any()))
                .willThrow(new ValidationException(List.of("firstName is required", "lastName is required")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                422, "Unprocessable Content", "The request is not valid", "/v1/familyties")
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].detail").value("firstName is required"))
                .andExpect(jsonPath("$.errors[1].detail").value("lastName is required"))
                .andExpect(jsonPath("$.errors[0].pointer").doesNotExist());
    }

    @Test
    @DisplayName("a request the MFA can't read, such as a body that isn't well-formed JSON → 400 problem details without the parser's details")
    void malformedRequest_is400() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new MalformedRequestException(
                "The request body is not well-formed JSON",
                new IllegalArgumentException("Unexpected character ('}' (code 125)) at [Source: secret-body]")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                400, "Bad Request", "The request body is not well-formed JSON", "/v1/familyties")
                .andExpect(content().string(not(containsString("secret-body"))));
    }

    // -----------------------------------------------------------------
    // The services behind the MFA fail
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an upstream service cannot be reached → 503 problem details")
    void upstreamUnavailable_is503() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new UpstreamUnavailableException(
                "microservice", new ConnectException("Connection refused: localhost/127.0.0.1:8081")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                503, "Service Unavailable", "The microservice is unavailable", "/v1/familyties")
                .andExpect(content().string(not(containsString("Connection refused"))));
    }

    @Test
    @DisplayName("an upstream service doesn't answer in time → 504 problem details")
    void upstreamTimeout_is504() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new UpstreamTimeoutException(
                "microservice", new SocketTimeoutException("Read timed out after 10000 ms")));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                504, "Gateway Timeout", "The microservice did not respond in time", "/v1/familyties")
                .andExpect(content().string(not(containsString("10000 ms"))));
    }

    @Test
    @DisplayName("an upstream service answers with an error or an unusable body → 502 problem details")
    void badUpstreamResponse_is502() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new BadUpstreamResponseException(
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
        given(handleRequestUseCase.handle(any(), any()))
                .willThrow(new NullPointerException("secret internal detail"));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                500, "Internal Server Error", "An unexpected error occurred", "/v1/familyties")
                .andExpect(content().string(not(containsString("secret internal detail"))))
                .andExpect(content().string(not(containsString("NullPointerException"))));
    }

    @Test
    @DisplayName("a Spring error, such as one an MFA's own strategy throws, keeps its status and detail")
    void springError_keepsItsStatus() throws Exception {
        given(handleRequestUseCase.handle(any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "No such channel"));

        expectProblem(mockMvc.perform(get("/v1/familyties")),
                404, "Not Found", "No such channel", "/v1/familyties");
    }

    // -----------------------------------------------------------------
    // The authentication endpoints
    // -----------------------------------------------------------------

    @Test
    @DisplayName("/auth/logout with a use case of the MFA's own that fails → 503 problem details, and the session has ended")
    void logoutUseCaseFails_is503AndSessionHasEnded() throws Exception {
        willThrow(new UpstreamUnavailableException("OIDC provider", new ConnectException()))
                .given(logoutUserUseCase).logout(any());
        MockHttpServletRequest login = new MockHttpServletRequest();
        UserSession.start(login, new MockHttpServletResponse(),
                new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe"));
        MockHttpSession session = (MockHttpSession) login.getSession(false);

        expectProblem(mockMvc.perform(post("/auth/logout").session(session)),
                503, "Service Unavailable", "The OIDC provider is unavailable", "/auth/logout");

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("problem details carry no members of the former error format")
    void problem_hasNoFormerMembers() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new AuthenticationException("Session expired"));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.messages").doesNotExist())
                .andExpect(jsonPath("$.path").doesNotExist())
                .andExpect(jsonPath("$.timestamp").doesNotExist());
    }

    // -----------------------------------------------------------------
    // The consuming application's own controllers are left alone, unless they ask for problem details
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an exception in a controller of the consuming application is not handled by the framework")
    void consumerControllerException_isNotHandled() {
        assertThatThrownBy(() -> mockMvc.perform(get("/consumer/fail")))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("the consumer's own failure");
    }

    @Test
    @DisplayName("a controller of the MFA's own, marked @MfeAdapterErrors, whose forward fails → 503 problem details")
    void forwardingConsumerController_getsProblemDetails() throws Exception {
        given(handleRequestUseCase.handle(any(), any())).willThrow(new UpstreamUnavailableException(
                "microservice", new ConnectException()));

        expectProblem(mockMvc.perform(get("/consumer/forward")),
                503, "Service Unavailable", "The microservice is unavailable", "/consumer/forward");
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

    // An MFA's own controller that forwards, and asks for the framework's problem details
    @RestController
    @MfeAdapterErrors
    static class ForwardingConsumerController {

        private final MfeAdapterProxy proxy;

        ForwardingConsumerController(MfeAdapterProxy proxy) {
            this.proxy = proxy;
        }

        @GetMapping("/consumer/forward")
        ResponseEntity<byte[]> forward(HttpServletRequest request) throws IOException {
            return proxy.forward(request);
        }
    }

    // Pass-through: these tests are about the answers, not about which operations are exposed
    private static ExposedOperations everything() {
        MfeAdapterProperties.ExposedOperations operations = new MfeAdapterProperties.ExposedOperations();
        operations.setPassThrough(true);
        return ExposedOperations.of(operations, false);
    }
}
