package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;

import javax.security.auth.x500.X500Principal;
import java.security.cert.X509Certificate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.x509;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gateway trust with the framework's default verifier, in the running application:
 * the API Gateway's headers count only on a request that carries the TLS client
 * certificate of a trusted gateway, and the granted scope limits the methods.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.gateway-trust.enabled=true",
        "mfe-adapter.api-gateway.trusted-subjects=api-gateway",
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@ActiveProfiles("test")
@DisplayName("Gateway trust through the gateway's client certificate")
@ExtendWith(OutputCaptureExtension.class)
class GatewayTrustTest {

    private static final String PATH = "/v1/familyties/lastnames/Smith";
    private static final String PERSONS = "/v1/familyties";
    private static final String SCOPE_DENIED = "The API key's scope does not allow this request";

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
    @TestPropertySource(properties = {
            "mfe-adapter.security.session.enabled=false",
            // info is off by default; exposed here to prove that an opted-in info endpoint needs no gateway
            "management.endpoints.web.exposure.include=health,info"
    })
    @DisplayName("with sessions off")
    class SessionsOff {

        @Test
        @DisplayName("the trusted gateway's request reaches the proxy")
        void trustedGateway_isProxied() throws Exception {
            mockMvc.perform(fromGateway(get(PATH), "CN=api-gateway", "READ"))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).should().handle(any(), any());
        }

        @Test
        @DisplayName("the gateway's headers without a client certificate → 403")
        void headersWithoutCertificate_areRejected() throws Exception {
            expectForbidden(mockMvc.perform(get(PATH)
                            .header("X-API-Key-Validated", "true")
                            .header("X-API-Key-Scope", "WRITE")),
                    "API key validation required");
        }

        @Test
        @DisplayName("the gateway's headers with another client's certificate → 403")
        void headersFromAnotherClient_areRejected() throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(get(PATH), "CN=some-other-client", "READ")),
                    "API key validation required");
        }

        @Test
        @DisplayName("the gateway's headers with a client certificate without a common name → 403")
        void certificateWithoutCommonName_isRejected() throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(get(PATH), "O=Example", "READ")),
                    "API key validation required");
        }

        @Test
        @DisplayName("an unknown scope from the trusted gateway → 403, and a warning that says why")
        void unknownScope_isRejected(CapturedOutput output) throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(get(PATH), "CN=api-gateway", "READ_WRITE")),
                    "API key validation required");
            assertThat(output).contains("Rejected request to '" + PATH + "': missing or unknown API-key scope");
        }

        @Test
        @DisplayName("a POST with the READ scope → 403: READ allows only safe methods")
        void postWithRead_isRejected() throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(post(PATH), "CN=api-gateway", "READ")), SCOPE_DENIED);
        }

        @Test
        @DisplayName("a DELETE with the AUDIT scope → 403: AUDIT is read-only")
        void deleteWithAudit_isRejected() throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(delete(PATH), "CN=api-gateway", "AUDIT")), SCOPE_DENIED);
        }

        @Test
        @DisplayName("a POST with the WRITE scope reaches the proxy")
        void postWithWrite_isProxied() throws Exception {
            mockMvc.perform(fromGateway(post(PERSONS), "CN=api-gateway", "WRITE"))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).should().handle(any(), any());
        }

        @Test
        @DisplayName("the health endpoint needs no gateway")
        void health_needsNoGateway() throws Exception {
            mockMvc.perform(get("/actuator/health"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("the info endpoint, when exposed, needs no gateway")
        void info_needsNoGateway() throws Exception {
            mockMvc.perform(get("/actuator/info"))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @TestPropertySource(properties = "mfe-adapter.security.session.enabled=true")
    @DisplayName("with sessions on")
    class SessionsOn {

        @Test
        @DisplayName("a POST with the WRITE scope but without a session → 401")
        void postWithWriteWithoutSession_needsSession() throws Exception {
            mockMvc.perform(fromGateway(post(PATH), "CN=api-gateway", "WRITE")
                            .with(TestSessions.csrfToken()))
                    .andExpect(status().isUnauthorized());

            then(handleRequestUseCase).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("a POST with the READ scope and a valid session → 403")
        void postWithReadWithSession_isRejected() throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(post(PATH), "CN=api-gateway", "READ")
                    .cookie(TestSessions.startSession(context))
                    .with(TestSessions.csrfToken())), SCOPE_DENIED);
        }

        @Test
        @DisplayName("a POST with the WRITE scope and a valid session reaches the proxy")
        void postWithWriteWithSession_isProxied() throws Exception {
            mockMvc.perform(fromGateway(post(PERSONS), "CN=api-gateway", "WRITE")
                            .cookie(TestSessions.startSession(context))
                            .with(TestSessions.csrfToken()))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).should().handle(any(), any());
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "mfe-adapter.security.session.enabled=false",
            "mfe-adapter.exposed-operations.operations[0].methods=GET",
            "mfe-adapter.exposed-operations.operations[0].path=/v1/audit/**",
            "mfe-adapter.exposed-operations.operations[0].scopes=AUDIT",
            "mfe-adapter.exposed-operations.operations[1].methods=GET",
            "mfe-adapter.exposed-operations.operations[1].path=/v1/**"
    })
    @DisplayName("with an exposed operation that requires the AUDIT scope")
    class ScopedOperation {

        @Test
        @DisplayName("a GET with the AUDIT scope reaches the proxy")
        void withAudit_isProxied() throws Exception {
            mockMvc.perform(fromGateway(get("/v1/audit/log"), "CN=api-gateway", "AUDIT"))
                    .andExpect(status().isOk());

            then(handleRequestUseCase).should().handle(any(), any());
        }

        @Test
        @DisplayName("a GET with the READ scope → 403, although READ allows a GET")
        void withRead_isRejected() throws Exception {
            expectForbidden(mockMvc.perform(fromGateway(get("/v1/audit/log"), "CN=api-gateway", "READ")),
                    SCOPE_DENIED);
        }
    }

    private void expectForbidden(ResultActions result, String detail) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value(detail));

        then(handleRequestUseCase).shouldHaveNoInteractions();
    }

    // A request as the gateway sends it: its client certificate, the validated header and the scope
    static MockHttpServletRequestBuilder fromGateway(MockHttpServletRequestBuilder request,
                                                            String subject, String scope) {
        return request
                .with(x509(certificate(subject)))
                .header("X-API-Key-Validated", "true")
                .header("X-API-Key-Scope", scope);
    }

    // Only the subject matters to the verifier; the TLS handshake has already checked the certificate
    private static X509Certificate certificate(String subject) {
        X509Certificate certificate = mock(X509Certificate.class);
        when(certificate.getSubjectX500Principal()).thenReturn(new X500Principal(subject));
        return certificate;
    }
}
