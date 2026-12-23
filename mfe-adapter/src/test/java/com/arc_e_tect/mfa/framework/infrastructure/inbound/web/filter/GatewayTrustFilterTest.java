package com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter;

import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.security.auth.x500.X500Principal;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("GatewayTrustFilter")
class GatewayTrustFilterTest {

    // -----------------------------------------------------------------
    // The default verifier: the gateway's client certificate, then its headers
    // -----------------------------------------------------------------

    @Nested
    @DisplayName("with the default X509GatewayTrustVerifier")
    class WithX509Verifier {

        private final GatewayTrustFilter filter = new GatewayTrustFilter(new X509GatewayTrustVerifier(properties()), false);

        @Test
        @DisplayName("the trusted gateway's request → passes through with its scope")
        void doFilter_fromTrustedGateway_passesThrough() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.setAttribute("jakarta.servlet.request.X509Certificate",
                    new X509Certificate[]{certificate("CN=api-gateway")});
            request.addHeader("X-API-Key-Validated", "true");
            request.addHeader("X-API-Key-Scope", "WRITE");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            verify(chain).doFilter(request, response);
            assertThat(request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE)).isEqualTo(ApiKeyScope.WRITE);
        }

        @Test
        @DisplayName("the gateway's headers from any other caller → 403")
        void doFilter_headersWithoutCertificate_returns403() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "true");
            request.addHeader("X-API-Key-Scope", "WRITE");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertForbiddenProblem(response);
            verifyNoInteractions(chain);
        }

        private static MfeAdapterProperties properties() {
            MfeAdapterProperties properties = new MfeAdapterProperties();
            properties.getApiGateway().setTrustedSubjects(List.of("api-gateway"));
            return properties;
        }

        private static X509Certificate certificate(String subject) {
            X509Certificate certificate = mock(X509Certificate.class);
            when(certificate.getSubjectX500Principal()).thenReturn(new X500Principal(subject));
            return certificate;
        }
    }

    // -----------------------------------------------------------------
    // An alternative verifier plugged in
    // -----------------------------------------------------------------

    @Nested
    @DisplayName("with an alternative GatewayTrustVerifier")
    class WithAlternativeVerifier {

        // Trusts only requests that carry the alternative's own proof
        private final GatewayTrustVerifier alternative = request ->
                "proof".equals(request.getHeader("X-Own-Proof"))
                        ? Optional.of(ApiKeyScope.AUDIT)
                        : Optional.empty();
        private final GatewayTrustFilter filter = new GatewayTrustFilter(alternative, false);

        @Test
        @DisplayName("the alternative's verdict decides: trusted → passes with the alternative's scope")
        void doFilter_trustedByAlternative_passesThrough() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-Own-Proof", "proof");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            verify(chain).doFilter(request, response);
            assertThat(request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE))
                    .isEqualTo(ApiKeyScope.AUDIT);
        }

        @Test
        @DisplayName("the alternative's verdict decides: the gateway's headers alone → 403")
        void doFilter_onlyDefaultHeader_returns403() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "true");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertForbiddenProblem(response);
            verifyNoInteractions(chain);
        }
    }

    // -----------------------------------------------------------------
    // Exemptions
    // -----------------------------------------------------------------

    @Nested
    @DisplayName("shouldNotFilter exemptions, with login on")
    class ExemptionsWithLogin {

        private final GatewayTrustFilter filter = new GatewayTrustFilter(request -> Optional.empty(), true);

        @Test
        @DisplayName("actuator health endpoint is exempt from verification")
        void shouldNotFilter_actuatorHealth_returnsTrue() {
            MockHttpServletRequest healthRequest = new MockHttpServletRequest("GET", "/actuator/health");
            assertThat(filter.shouldNotFilter(healthRequest)).isTrue();
        }

        @Test
        @DisplayName("actuator info endpoint is exempt from verification")
        void shouldNotFilter_actuatorInfo_returnsTrue() {
            MockHttpServletRequest infoRequest = new MockHttpServletRequest("GET", "/actuator/info");
            assertThat(filter.shouldNotFilter(infoRequest)).isTrue();
        }

        @Test
        @DisplayName("/auth/login is exempt – browser redirect carries no gateway proof")
        void shouldNotFilter_authLogin_returnsTrue() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/login");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("/auth/callback is exempt – IdP redirect carries no gateway proof")
        void shouldNotFilter_authCallback_returnsTrue() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/callback");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("/auth/logout is exempt – browser navigation carries no gateway proof")
        void shouldNotFilter_authLogout_returnsTrue() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/logout");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("API endpoint is NOT exempt from verification")
        void shouldNotFilter_apiEndpoint_returnsFalse() {
            MockHttpServletRequest apiRequest = new MockHttpServletRequest("GET", "/api/customers");
            assertThat(filter.shouldNotFilter(apiRequest)).isFalse();
        }
    }

    @Nested
    @DisplayName("shouldNotFilter exemptions, with login off")
    class ExemptionsWithoutLogin {

        private final GatewayTrustFilter filter = new GatewayTrustFilter(request -> Optional.empty(), false);

        @Test
        @DisplayName("actuator health endpoint is still exempt from verification")
        void shouldNotFilter_actuatorHealth_returnsTrue() {
            MockHttpServletRequest healthRequest = new MockHttpServletRequest("GET", "/actuator/health");
            assertThat(filter.shouldNotFilter(healthRequest)).isTrue();
        }

        @Test
        @DisplayName("/auth/login is NOT exempt – without login it is an ordinary path to the microservice")
        void shouldNotFilter_authLogin_returnsFalse() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/login");
            assertThat(filter.shouldNotFilter(request)).isFalse();
        }
    }

    @Nested
    @DisplayName("under a servlet context path")
    class UnderContextPath {

        private final AtomicInteger verifications = new AtomicInteger();
        // Trusts only requests that carry its own proof, and counts how often it is asked
        private final GatewayTrustVerifier verifier = request -> {
            verifications.incrementAndGet();
            return "proof".equals(request.getHeader("X-Own-Proof")) ? Optional.of(ApiKeyScope.READ) : Optional.empty();
        };

        @ParameterizedTest
        @ValueSource(strings = {"/mfa/actuator/health", "/mfa/actuator/info", "/mfa/auth/login", "/mfa/auth/callback"})
        @DisplayName("exempts the same paths within the application, with login on, without asking the verifier")
        void exempt(String path) throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = underContextPath(path);
            MockHttpServletResponse response = new MockHttpServletResponse();

            new GatewayTrustFilter(verifier, true).doFilter(request, response, chain);

            verify(chain).doFilter(request, response);
            assertThat(verifications).hasValue(0);
        }

        @Test
        @DisplayName("with login off, verifies a request in /auth within the application")
        void authWithoutLogin() {
            assertThat(new GatewayTrustFilter(verifier, false).shouldNotFilter(underContextPath("/mfa/auth/login")))
                    .isFalse();
        }

        @Test
        @DisplayName("verifies any other request, and refuses it without gateway proof with 403, naming the full request URI")
        void refusesWithoutProof() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletResponse response = new MockHttpServletResponse();

            new GatewayTrustFilter(verifier, true).doFilter(underContextPath("/mfa/v1/items"), response, chain);

            assertThat(verifications).hasValue(1);
            assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
            assertThat(JsonMapper.shared().readTree(response.getContentAsString()).path("instance").asString())
                    .isEqualTo("/mfa/v1/items");
            verifyNoInteractions(chain);
        }

        @Test
        @DisplayName("verifies any other request, and lets it through with gateway proof")
        void passesWithProof() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = underContextPath("/mfa/v1/items");
            request.addHeader("X-Own-Proof", "proof");
            MockHttpServletResponse response = new MockHttpServletResponse();

            new GatewayTrustFilter(verifier, true).doFilter(request, response, chain);

            assertThat(verifications).hasValue(1);
            verify(chain).doFilter(request, response);
        }

        @Test
        @DisplayName("verifies a request whose path only lies under the exempt paths with the context path in front")
        void contextPathIsNotPartOfTheExemption() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health/v1/items");
            request.setContextPath("/actuator/health");

            assertThat(new GatewayTrustFilter(verifier, true).shouldNotFilter(request)).isFalse();
        }

        private static MockHttpServletRequest underContextPath(String requestUri) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", requestUri);
            request.setContextPath("/mfa");
            return request;
        }
    }

    // The 403 answer is RFC 9457 problem details
    private static void assertForbiddenProblem(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        JsonNode problem = JsonMapper.shared().readTree(response.getContentAsString());
        assertThat(problem.has("type")).isFalse(); // about:blank (RFC 9457 §3.1.1)
        assertThat(problem.path("title").asString()).isEqualTo("Forbidden");
        assertThat(problem.path("status").asInt()).isEqualTo(403);
        assertThat(problem.path("detail").asString()).isEqualTo("API key validation required");
        assertThat(problem.path("instance").asString()).isEqualTo("/api/items");
    }
}
