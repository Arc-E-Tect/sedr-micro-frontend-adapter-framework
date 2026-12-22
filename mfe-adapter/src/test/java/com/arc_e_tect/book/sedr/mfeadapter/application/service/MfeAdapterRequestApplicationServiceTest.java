package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.ValidationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ValidationResult;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("MfeAdapterRequestApplicationService")
class MfeAdapterRequestApplicationServiceTest {

    @Mock
    private InnerTokenServicePort innerTokenService;
    @Mock
    private MicroserviceClientPort microserviceClient;

    private MfeAdapterRequestApplicationService service;

    private static final UserToken USER_TOKEN = new UserToken(
            "user-token-value", Instant.now().plusSeconds(3600), "user-sub-123");
    private static final InnerToken INNER_TOKEN = new InnerToken(
            "inner-token-value", Map.of("role", "ADMIN"), Instant.now().plusSeconds(300));

    @BeforeEach
    void setUp() {
        // No SPI implementations registered – framework no-ops
        service = new MfeAdapterRequestApplicationService(
                innerTokenService::swapForInnerToken, microserviceClient,
                List.of(), List.of(), List.of());
    }

    @Test
    @DisplayName("happy path: swaps the user token → forwards request → returns response")
    void handle_userToken_forwardsAndReturnsResponse() {
        ProxiedRequest request = buildRequest();
        ProxiedResponse expectedResponse = ProxiedResponse.builder()
                .statusCode(200)
                .body("{\"id\":1}".getBytes())
                .build();

        when(innerTokenService.swapForInnerToken(USER_TOKEN)).thenReturn(INNER_TOKEN);
        when(microserviceClient.forward(request, INNER_TOKEN)).thenReturn(expectedResponse);

        ProxiedResponse actual = service.handle(request, USER_TOKEN);

        assertThat(actual.getStatusCode()).isEqualTo(200);
        assertThat(actual.getBody()).isEqualTo("{\"id\":1}".getBytes());
        verify(microserviceClient).forward(request, INNER_TOKEN);
    }

    @Test
    @DisplayName("token exchange on, but no user token → AuthenticationException, and nothing is forwarded")
    void handle_tokenExchangeWithoutUserToken_throwsAuthenticationException() {
        assertThatThrownBy(() -> service.handle(buildRequest(), null))
                .isInstanceOf(AuthenticationException.class)
                .hasMessage("The session holds no user token");

        verify(innerTokenService, never()).swapForInnerToken(any());
        verify(microserviceClient, never()).forward(any(), any());
    }

    @Test
    @DisplayName("validator rejects request → ValidationException, before the token exchange and the forwarding")
    void handle_validatorRejectsRequest_throwsValidationException() {
        RequestValidator rejectingValidator = request -> ValidationResult.failure("Country code XY not found");

        service = new MfeAdapterRequestApplicationService(
                innerTokenService::swapForInnerToken, microserviceClient,
                List.of(rejectingValidator), List.of(), List.of());

        assertThatThrownBy(() -> service.handle(buildRequest(), USER_TOKEN))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Country code XY not found");

        // An invalid request costs no call to the Authorization Service
        verify(innerTokenService, never()).swapForInnerToken(any());
        verify(microserviceClient, never()).forward(any(), any());
    }

    @Test
    @DisplayName("no user token and an invalid request → AuthenticationException: the validators don't see a request without one")
    void handle_invalidRequestWithoutUserToken_throwsAuthenticationException() {
        RequestValidator validator = org.mockito.Mockito.mock(RequestValidator.class);

        service = new MfeAdapterRequestApplicationService(
                innerTokenService::swapForInnerToken, microserviceClient,
                List.of(validator), List.of(), List.of());

        assertThatThrownBy(() -> service.handle(buildRequest(), null))
                .isInstanceOf(AuthenticationException.class)
                .hasMessage("The session holds no user token");

        org.mockito.Mockito.verifyNoInteractions(validator);
        verify(innerTokenService, never()).swapForInnerToken(any());
    }

    @Test
    @DisplayName("request transformer is applied before forwarding")
    void handle_requestTransformerApplied() {
        ProxiedRequest original = buildRequest();
        ProxiedRequest transformed = ProxiedRequest.builder()
                .method("GET").path("/api/v2/items").build();

        RequestTransformer transformer = req -> transformed;
        ProxiedResponse msResponse = ProxiedResponse.builder().statusCode(200).build();

        service = new MfeAdapterRequestApplicationService(
                innerTokenService::swapForInnerToken, microserviceClient,
                List.of(), List.of(transformer), List.of());

        when(innerTokenService.swapForInnerToken(USER_TOKEN)).thenReturn(INNER_TOKEN);
        when(microserviceClient.forward(transformed, INNER_TOKEN)).thenReturn(msResponse);

        ProxiedResponse result = service.handle(original, USER_TOKEN);

        assertThat(result.getStatusCode()).isEqualTo(200);
        // Verify the transformer's output was forwarded, not the original
        verify(microserviceClient).forward(transformed, INNER_TOKEN);
    }

    @Test
    @DisplayName("response transformer is applied to the MS response")
    void handle_responseTransformerApplied() {
        ProxiedRequest request = buildRequest();
        ProxiedResponse msResponse = ProxiedResponse.builder().statusCode(200)
                .body("raw".getBytes()).build();
        ProxiedResponse transformedResponse = ProxiedResponse.builder().statusCode(200)
                .body("transformed".getBytes()).build();

        ResponseTransformer transformer = (resp, req) -> transformedResponse;

        service = new MfeAdapterRequestApplicationService(
                innerTokenService::swapForInnerToken, microserviceClient,
                List.of(), List.of(), List.of(transformer));

        when(innerTokenService.swapForInnerToken(USER_TOKEN)).thenReturn(INNER_TOKEN);
        when(microserviceClient.forward(request, INNER_TOKEN)).thenReturn(msResponse);

        ProxiedResponse result = service.handle(request, USER_TOKEN);

        assertThat(new String(result.getBody())).isEqualTo("transformed");
    }

    @Test
    @DisplayName("sessions and token exchange off: forwards without a token")
    void handle_sessionsAndTokenExchangeOff_forwardsWithoutToken() {
        service = new MfeAdapterRequestApplicationService(
                null, microserviceClient, List.of(), List.of(), List.of());
        ProxiedRequest request = ProxiedRequest.builder()
                .method("GET")
                .path("/api/items")
                .build();
        ProxiedResponse msResponse = ProxiedResponse.builder().statusCode(200).build();
        when(microserviceClient.forward(request, null)).thenReturn(msResponse);

        ProxiedResponse result = service.handle(request, null);

        assertThat(result).isSameAs(msResponse);
    }

    @Test
    @DisplayName("validator.supports() returns false → validator.validate() is never called")
    void handle_validatorSupportsReturnsFalse_validatorSkipped() {
        RequestValidator nonApplicableValidator = new RequestValidator() {
            @Override
            public boolean supports(ProxiedRequest request) { return false; }
            @Override
            public ValidationResult validate(ProxiedRequest request) {
                throw new AssertionError("validate() must not be called when supports()=false");
            }
        };

        service = new MfeAdapterRequestApplicationService(
                innerTokenService::swapForInnerToken, microserviceClient,
                List.of(nonApplicableValidator), List.of(), List.of());

        ProxiedResponse msResponse = ProxiedResponse.builder().statusCode(200).build();
        when(innerTokenService.swapForInnerToken(USER_TOKEN)).thenReturn(INNER_TOKEN);
        when(microserviceClient.forward(any(), any())).thenReturn(msResponse);

        ProxiedResponse result = service.handle(buildRequest(), USER_TOKEN);

        assertThat(result.getStatusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("no token for the microservice → request forwarded without one")
    void handle_noTokenForMicroservice_forwardsWithoutToken() {
        service = new MfeAdapterRequestApplicationService(
                null, microserviceClient, List.of(), List.of(), List.of());

        ProxiedRequest request = buildRequest();
        ProxiedResponse msResponse = ProxiedResponse.builder().statusCode(200).build();
        when(microserviceClient.forward(request, null)).thenReturn(msResponse);

        ProxiedResponse result = service.handle(request, USER_TOKEN);

        assertThat(result).isSameAs(msResponse);
    }

    @Test
    @DisplayName("the user token itself is for the microservice → request forwarded with it")
    void handle_userTokenForMicroservice_forwardsWithUserToken() {
        service = new MfeAdapterRequestApplicationService(
                userToken -> userToken, microserviceClient, List.of(), List.of(), List.of());

        ProxiedRequest request = buildRequest();
        ProxiedResponse msResponse = ProxiedResponse.builder().statusCode(200).build();
        when(microserviceClient.forward(request, USER_TOKEN)).thenReturn(msResponse);

        assertThat(service.handle(request, USER_TOKEN)).isSameAs(msResponse);
    }

    @Test
    @DisplayName("the user token itself is for the microservice, but there is none → AuthenticationException")
    void handle_userTokenForMicroserviceWithoutUserToken_throwsAuthenticationException() {
        service = new MfeAdapterRequestApplicationService(
                userToken -> userToken, microserviceClient, List.of(), List.of(), List.of());

        assertThatThrownBy(() -> service.handle(buildRequest(), null))
                .isInstanceOf(AuthenticationException.class)
                .hasMessage("The session holds no user token");

        verify(microserviceClient, never()).forward(any(), any());
    }

    @Test
    @DisplayName("an error answer of the microservice goes through the response transformers that support it")
    void handle_errorAnswer_passesThroughSupportingTransformers() {
        ResponseTransformer errorsOnly = new ResponseTransformer() {
            @Override
            public boolean supports(ProxiedResponse response) { return response.getStatusCode() >= 400; }

            @Override
            public ProxiedResponse transform(ProxiedResponse response, ProxiedRequest originalRequest) {
                return ProxiedResponse.builder()
                        .statusCode(response.getStatusCode())
                        .body("{\"melding\":\"Niet gevonden\"}".getBytes())
                        .build();
            }
        };
        ResponseTransformer successOnly = new ResponseTransformer() {
            @Override
            public boolean supports(ProxiedResponse response) { return response.getStatusCode() < 400; }

            @Override
            public ProxiedResponse transform(ProxiedResponse response, ProxiedRequest originalRequest) {
                throw new AssertionError("transform() must not be called when supports()=false");
            }
        };
        service = new MfeAdapterRequestApplicationService(
                null, microserviceClient, List.of(), List.of(), List.of(successOnly, errorsOnly));
        when(microserviceClient.forward(any(), any())).thenReturn(ProxiedResponse.builder()
                .statusCode(404).body("{\"message\":\"Not found\"}".getBytes()).build());

        ProxiedResponse result = service.handle(buildRequest(), USER_TOKEN);

        assertThat(result.getStatusCode()).isEqualTo(404);
        assertThat(new String(result.getBody())).isEqualTo("{\"melding\":\"Niet gevonden\"}");
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private ProxiedRequest buildRequest() {
        return ProxiedRequest.builder()
                .method("GET")
                .path("/api/items")
                .build();
    }
}
