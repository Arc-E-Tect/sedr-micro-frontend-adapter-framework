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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.ConnectException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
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
 * controllers answer, in the {@code ErrorResponse} format, when handling a
 * request fails.
 */
@DisplayName("MfeAdapterExceptionHandler")
class MfeAdapterExceptionHandlerTest {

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
                .headers(Map.of("Content-Type", List.of("application/json"), "X-Custom-Header", List.of("keep-me")))
                .body("{\"message\":\"No person with that last name\"}".getBytes())
                .build());

        mockMvc.perform(get("/v1/familyties/lastnames/Ghost"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Custom-Header", "keep-me"))
                .andExpect(content().json("{\"message\":\"No person with that last name\"}"));
    }

    // -----------------------------------------------------------------
    // The MFA's own answers
    // -----------------------------------------------------------------

    @Test
    @DisplayName("no session cookie while sessions are required → 401 ErrorResponse")
    void noSessionCookie_is401ErrorResponse() throws Exception {
        props.getSession().setRequired(true);

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("unauthorized"))
                .andExpect(jsonPath("$.messages[0]").value("No session cookie"))
                .andExpect(jsonPath("$.path").value("/v1/familyties"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("AuthenticationException → 401 ErrorResponse")
    void authenticationException_is401() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new AuthenticationException("Session expired"));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("unauthorized"));
    }

    @Test
    @DisplayName("ValidationException → 422 ErrorResponse with every validation error")
    void validationException_is422() throws Exception {
        given(handleRequestUseCase.handle(any()))
                .willThrow(new ValidationException(List.of("firstName is required", "lastName is required")));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("unprocessable_entity"))
                .andExpect(jsonPath("$.messages[0]").value("firstName is required"))
                .andExpect(jsonPath("$.messages[1]").value("lastName is required"));
    }

    // -----------------------------------------------------------------
    // The services behind the MFA fail
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an upstream service cannot be reached → 503 ErrorResponse")
    void upstreamUnavailable_is503() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new UpstreamUnavailableException(
                "microservice", new ConnectException("Connection refused: localhost/127.0.0.1:8081")));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.error").value("service_unavailable"))
                .andExpect(jsonPath("$.messages[0]").value("The microservice is unavailable"))
                .andExpect(content().string(not(containsString("Connection refused"))));
    }

    @Test
    @DisplayName("an upstream service answers with an error or an unusable body → 502 ErrorResponse")
    void badUpstreamResponse_is502() throws Exception {
        given(handleRequestUseCase.handle(any())).willThrow(new BadUpstreamResponseException(
                "authorization service", new IllegalStateException("500 Internal Server Error from POST /token/swap")));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.error").value("bad_gateway"))
                .andExpect(jsonPath("$.messages[0]").value("The authorization service returned an unusable response"))
                .andExpect(content().string(not(containsString("token/swap"))));
    }

    // -----------------------------------------------------------------
    // The MFA itself fails
    // -----------------------------------------------------------------

    @Test
    @DisplayName("an unexpected exception inside the MFA → 500 ErrorResponse without internal details")
    void unexpectedException_is500WithoutDetails() throws Exception {
        given(handleRequestUseCase.handle(any()))
                .willThrow(new NullPointerException("secret internal detail"));

        mockMvc.perform(get("/v1/familyties"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("internal_server_error"))
                .andExpect(jsonPath("$.messages[0]").value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("secret internal detail"))))
                .andExpect(content().string(not(containsString("NullPointerException"))));
    }

    // -----------------------------------------------------------------
    // The authentication endpoints
    // -----------------------------------------------------------------

    @Test
    @DisplayName("/auth/callback without a code → 400 ErrorResponse")
    void authCallbackWithoutCode_is400ErrorResponse() throws Exception {
        mockMvc.perform(get("/auth/callback"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("bad_request"))
                .andExpect(jsonPath("$.path").value("/auth/callback"));
    }

    @Test
    @DisplayName("/auth/callback when the OIDC provider cannot be reached → 503 ErrorResponse")
    void authCallbackOidcProviderUnavailable_is503() throws Exception {
        given(authenticateUserUseCase.authenticate(anyString(), anyString()))
                .willThrow(new UpstreamUnavailableException("OIDC provider", new ConnectException()));

        mockMvc.perform(get("/auth/callback").param("code", "abc"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("service_unavailable"))
                .andExpect(jsonPath("$.messages[0]").value("The OIDC provider is unavailable"))
                .andExpect(jsonPath("$.path").value("/auth/callback"));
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

    @RestController
    static class ConsumerController {

        @GetMapping("/consumer/fail")
        String fail() {
            throw new IllegalStateException("the consumer's own failure");
        }
    }
}
