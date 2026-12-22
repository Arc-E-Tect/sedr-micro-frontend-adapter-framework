package com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter;

import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.security.auth.x500.X500Principal;
import java.security.cert.X509Certificate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The default gateway-trust verifier: the header of the API Gateway counts only
 * on a request whose TLS client certificate names a trusted gateway.
 */
@DisplayName("X509GatewayTrustVerifier")
@ExtendWith(OutputCaptureExtension.class)
class X509GatewayTrustVerifierTest {

    /** The request attribute under which the servlet container puts the client's certificate chain. */
    private static final String CERTIFICATE_ATTRIBUTE = "jakarta.servlet.request.X509Certificate";

    private MfeAdapterProperties properties;
    private X509GatewayTrustVerifier verifier;

    @BeforeEach
    void setUp() {
        properties = new MfeAdapterProperties();
        properties.getApiGateway().setTrustedSubjects(List.of("api-gateway"));
        verifier = new X509GatewayTrustVerifier(properties);
    }

    @Nested
    @DisplayName("with the certificate of a trusted gateway")
    class TrustedGateway {

        @Test
        @DisplayName("the validated header and a scope → trusted, with that scope")
        void validatedWithScope_isTrusted(CapturedOutput output) {
            MockHttpServletRequest request = fromGateway("CN=api-gateway, O=Example");
            request.addHeader("X-API-Key-Validated", "true");
            request.addHeader("X-API-Key-Scope", "WRITE");

            assertThat(verifier.verify(request)).contains(ApiKeyScope.WRITE);
            assertThat(output).doesNotContain("Rejected request");
        }

        @Test
        @DisplayName("the header values are matched regardless of case")
        void headerValuesIgnoreCase_isTrusted() {
            MockHttpServletRequest request = fromGateway("CN=api-gateway");
            request.addHeader("X-API-Key-Validated", "TRUE");
            request.addHeader("X-API-Key-Scope", "read");

            assertThat(verifier.verify(request)).contains(ApiKeyScope.READ);
        }

        @Test
        @DisplayName("without the validated header → rejected: the gateway did not validate an API key")
        void notValidated_isRejected() {
            MockHttpServletRequest request = fromGateway("CN=api-gateway");
            request.addHeader("X-API-Key-Scope", "READ");

            assertThat(verifier.verify(request)).isEmpty();
        }

        @Test
        @DisplayName("with the validated header set to 'false' → rejected")
        void validatedFalse_isRejected() {
            MockHttpServletRequest request = fromGateway("CN=api-gateway");
            request.addHeader("X-API-Key-Validated", "false");
            request.addHeader("X-API-Key-Scope", "READ");

            assertThat(verifier.verify(request)).isEmpty();
        }

        @Test
        @DisplayName("the headers and the value that the MFA configured → trusted; the defaults no longer count")
        void configuredHeadersAndValue_areTheOnesThatCount() {
            properties.getApiGateway().setValidatedHeader("X-Gateway-Checked");
            properties.getApiGateway().setValidatedValue("yes");
            properties.getApiGateway().setScopeHeader("X-Gateway-Scope");
            MockHttpServletRequest configured = fromGateway("CN=api-gateway");
            configured.addHeader("X-Gateway-Checked", "yes");
            configured.addHeader("X-Gateway-Scope", "READ");
            MockHttpServletRequest withDefaultValue = fromGateway("CN=api-gateway");
            withDefaultValue.addHeader("X-Gateway-Checked", "true");
            withDefaultValue.addHeader("X-Gateway-Scope", "READ");

            assertThat(verifier.verify(configured)).contains(ApiKeyScope.READ);
            assertThat(verifier.verify(withDefaultValue)).isEmpty();
        }

        @Test
        @DisplayName("without a scope → rejected, instead of assuming READ")
        void noScope_isRejected() {
            MockHttpServletRequest request = fromGateway("CN=api-gateway");
            request.addHeader("X-API-Key-Validated", "true");

            assertThat(verifier.verify(request)).isEmpty();
        }

        @ParameterizedTest(name = "scope ''{0}''")
        @ValueSource(strings = {"READ_WRITE", "ADMIN", " "})
        @DisplayName("with an unknown scope → rejected, instead of assuming READ")
        void unknownScope_isRejected(String scope, CapturedOutput output) {
            MockHttpServletRequest request = fromGateway("CN=api-gateway");
            request.addHeader("X-API-Key-Validated", "true");
            request.addHeader("X-API-Key-Scope", scope);

            assertThat(verifier.verify(request)).isEmpty();
            assertThat(output).contains("Rejected request to '/v1/familyties': missing or unknown API-key scope");
        }
    }

    @Nested
    @DisplayName("without the certificate of a trusted gateway")
    class UntrustedCaller {

        @Test
        @DisplayName("no client certificate → rejected, whatever the headers say")
        void noCertificate_isRejected() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/familyties");
            request.addHeader("X-API-Key-Validated", "true");
            request.addHeader("X-API-Key-Scope", "WRITE");

            assertThat(verifier.verify(request)).isEmpty();
        }

        @Test
        @DisplayName("an empty certificate chain → rejected")
        void emptyChain_isRejected() {
            MockHttpServletRequest request = validatedRequest();
            request.setAttribute(CERTIFICATE_ATTRIBUTE, new X509Certificate[0]);

            assertThat(verifier.verify(request)).isEmpty();
        }

        @Test
        @DisplayName("the certificate of another client → rejected")
        void otherSubject_isRejected() {
            MockHttpServletRequest request = validatedRequest();
            request.setAttribute(CERTIFICATE_ATTRIBUTE, new X509Certificate[]{certificate("CN=some-other-client")});

            assertThat(verifier.verify(request)).isEmpty();
        }

        @Test
        @DisplayName("a certificate without a common name → rejected")
        void noCommonName_isRejected() {
            MockHttpServletRequest request = validatedRequest();
            request.setAttribute(CERTIFICATE_ATTRIBUTE, new X509Certificate[]{certificate("O=Example")});

            assertThat(verifier.verify(request)).isEmpty();
        }

        @Test
        @DisplayName("only the client's own certificate counts, not one further up its chain")
        void trustedSubjectFurtherUpTheChain_isRejected() {
            MockHttpServletRequest request = validatedRequest();
            request.setAttribute(CERTIFICATE_ATTRIBUTE, new X509Certificate[]{
                    certificate("CN=some-other-client"), certificate("CN=api-gateway")});

            assertThat(verifier.verify(request)).isEmpty();
        }
    }

    @Test
    @DisplayName("refuses to be created without a trusted gateway subject")
    void withoutTrustedSubject_refusesToStart() {
        MfeAdapterProperties noSubjects = new MfeAdapterProperties();

        assertThatThrownBy(() -> new X509GatewayTrustVerifier(noSubjects))
                .hasMessageContaining("mfe-adapter.api-gateway.trusted-subjects");
    }

    private static MockHttpServletRequest validatedRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/familyties");
        request.addHeader("X-API-Key-Validated", "true");
        request.addHeader("X-API-Key-Scope", "READ");
        return request;
    }

    private static MockHttpServletRequest fromGateway(String subject) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/familyties");
        request.setAttribute(CERTIFICATE_ATTRIBUTE, new X509Certificate[]{certificate(subject)});
        return request;
    }

    // Only the subject matters to the verifier; the TLS handshake has already checked the certificate
    private static X509Certificate certificate(String subject) {
        X509Certificate certificate = mock(X509Certificate.class);
        when(certificate.getSubjectX500Principal()).thenReturn(new X500Principal(subject));
        return certificate;
    }
}
